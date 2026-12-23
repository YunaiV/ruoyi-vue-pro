package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_DESIGN;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_DESIGN;

/**
 * AJ 报表 Service 实现类，移植自 AJ-Report 的 ReportServiceImpl
 *
 * report_aj_report 单表的读写底座：文档域（Excel、Word、PDF）、大屏域、打印域各自的 Controller、Service 都经它读写同一张表。
 * 带 types 参数的方法只操作这些类型的行：类型不在其中的编号、编码一律按不存在处理（getReport 等返回 null）
 *
 * 与 AJ 原版的差异：
 * 1. 基本信息与设计内容在同一行（源的大屏、Excel 内容各有子表）：删除、复制都只动这一行，不需要级联
 *    为什么不对齐？一行一张报表，内容不会与目录脱节；修改基本信息、保存设计共用一个版本号
 * 2. 删除为逻辑删除（源为物理删除），并在同一个事务里撤销该报表的全部分享（源保留分享）
 *    为什么不对齐？同宿主约定，BaseDO 统一逻辑删除；分享保留的话，同编码重建的新报表会被旧链接打开
 * 3. 编码在同租户未删除的报表里唯一，由数据库唯一索引保证（建在只对未删除行有值的生成列上；源只在应用层查重）
 * 4. 下载次数在数据库里原子加一，不动版本号（源为读后改，且第一次下载不计数）
 * 5. 芋道新增可见范围：指定用户、角色后，只有创建人、管理员和命中的人能访问这张报表；列表不按它过滤
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjReportServiceImpl implements AjReportService {

    @Resource
    private AjReportMapper reportMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AjShareService shareService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private RoleApi roleApi;
    @Resource
    private PermissionApi permissionApi;

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_CREATE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_CREATE_SUCCESS)
    public Long createReport(AjReportSaveReqVO createReqVO, Collection<String> types) {
        // 1. 校验类型属于本功能域、编码在同租户未删除的报表（含打印模板）中唯一
        if (!types.contains(createReqVO.getType())) {
            throw exception(AJ_REPORT_TYPE_NOT_SUPPORTED, createReqVO.getType());
        }
        validateReportCodeUnique(createReqVO.getCode());

        // 2. 插入报表：刚创建时没有设计内容；可见范围默认全部
        AjReportDO report = BeanUtils.toBean(createReqVO, AjReportDO.class,
                obj -> obj.setId(null).setVersion(null).setDownloadCount(0L));
        if (hasViewScope(createReqVO)) {
            fillViewScope(report, createReqVO);
            validateViewScopeIds(report);
        }
        reportMapper.insert(report);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return report.getId();
    }

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = AJ_REPORT_UPDATE_SUCCESS)
    public void updateReport(AjReportSaveReqVO updateReqVO, Collection<String> types) {
        // 1.1 校验存在、在可见范围内、版本号必填；编码、类型不可修改
        //     调用方已校验所属功能域的更新权限；在可见范围内的人都可以修改可见范围
        AjReportDO oldReport = validateReportExists(updateReqVO.getId(), types);
        validateReportReadable(oldReport);
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_REPORT_VERSION_REQUIRED);
        }
        if (ObjUtil.notEqual(oldReport.getCode(), updateReqVO.getCode())
                || ObjUtil.notEqual(oldReport.getType(), updateReqVO.getType())) {
            throw exception(AJ_REPORT_IMMUTABLE);
        }

        // 1.2 基本信息：编号、编码、类型、版本号不写入（由条件更新的 where 和 version + 1 处理），审计字段请求里没有；
        //     其它字段为 null 时不更新（前端清空时传空串）；可见范围三个字段都没传时都是 null，不更新
        AjReportDO updateObj = BeanUtils.toBean(updateReqVO, AjReportDO.class,
                obj -> obj.setId(null).setCode(null).setType(null).setVersion(null));
        // 1.3 可见范围：三个字段都没传表示不修改；传了且与库里不同才算修改。有更新权限、在可见范围内的人都可以改，名单里的用户、角色须属于当前租户
        if (hasViewScope(updateReqVO)) {
            fillViewScope(updateObj, updateReqVO);
            if (isViewScopeChanged(oldReport, updateObj)) {
                validateViewScopeIds(updateObj);
            }
        }

        // 2. 更新：版本号不一致时不更新
        if (reportMapper.updateByIdAndTypesAndVersion(oldReport.getId(), types, updateReqVO.getVersion(), updateObj) == 0) {
            throw buildUpdateFailedException(oldReport.getId(), types);
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", oldReport.setName(updateReqVO.getName()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_REPORT_DELETE_SUCCESS)
    public void deleteReport(Long id, Collection<String> types) {
        // 1. 校验存在、在可见范围内
        //    不加锁：并发删除同一张报表时，后到的一方在 2.2 影响 0 行，按不存在报错并回滚
        AjReportDO report = validateReportExists(id, types);
        validateReportReadable(report);

        // 2.1 撤销该报表的全部分享：与删除在同一个事务里，任何一步失败一起回滚；之后同编码重建，旧链接、旧令牌都不会恢复
        shareService.deleteShareListByReportCode(report.getCode());
        // 2.2 逻辑删除报表；之后同编码可以重新创建
        if (reportMapper.deleteByIdAndTypes(id, types) == 0) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReportList(List<Long> ids, Collection<String> types) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteReport(id, types));
    }

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_COPY_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_COPY_SUCCESS)
    public Long copyReport(AjReportCopyReqVO copyReqVO, Collection<String> types) {
        // 1. 校验源报表存在、在可见范围内，新编码唯一
        AjReportDO source = copyReqVO.getId() == null ? null : reportMapper.selectWithContentById(copyReqVO.getId(), types);
        if (source == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        validateReportReadable(source);
        validateReportCodeUnique(copyReqVO.getCode());

        // 2. 复制：逐列取值，不整行照搬。业务列、可见范围、设计内容取源报表（含下载次数、状态，与一期一致）；
        //    编号、审计字段由新增重新生成，版本号取库列默认值 0；分享不复制
        AjReportDO copy = new AjReportDO().setCode(copyReqVO.getCode()).setName(copyReqVO.getName())
                .setType(source.getType()).setGroupName(source.getGroupName()).setPicUrl(source.getPicUrl())
                .setDescription(source.getDescription()).setAuthor(source.getAuthor()).setStatus(source.getStatus())
                .setDownloadCount(source.getDownloadCount())
                .setViewScope(source.getViewScope()).setViewUserIds(source.getViewUserIds()).setViewRoleIds(source.getViewRoleIds())
                .setContent(source.getContent()).setSetCodes(source.getSetCodes()).setSetParam(source.getSetParam());
        reportMapper.insert(copy);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", copy);
        LogRecordContext.putVariable("sourceReportCode", source.getCode());
        return copy.getId();
    }

    /**
     * 校验报表存在且类型在给定范围内；返回的记录不含模板内容
     *
     * @param id 报表编号，为空时按不存在处理
     * @param types 允许的报表类型
     * @return 报表
     */
    @VisibleForTesting
    AjReportDO validateReportExists(Long id, Collection<String> types) {
        AjReportDO report = id == null ? null : reportMapper.selectMetaById(id, types);
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        return report;
    }

    /**
     * 校验编码在同租户未删除的报表、打印模板里唯一；并发创建同编码时由数据库唯一索引拦下
     */
    @VisibleForTesting
    void validateReportCodeUnique(String reportCode) {
        if (reportMapper.selectMetaByCode(reportCode) != null) {
            throw exception(AJ_REPORT_CODE_DUPLICATE);
        }
    }

    /**
     * 构建条件更新影响 0 行时的异常：报表已不存在（被删除、类型不符），或版本号不一致
     */
    private ServiceException buildUpdateFailedException(Long id, Collection<String> types) {
        AjReportDO report = reportMapper.selectMetaById(id, types);
        return exception(report == null ? AJ_REPORT_NOT_EXISTS : AJ_DATA_VERSION_CONFLICT);
    }

    @Override
    public AjReportDO getReport(Long id, Collection<String> types) {
        return id == null ? null : reportMapper.selectMetaById(id, types);
    }

    @Override
    public AjReportDO getReportByCode(String reportCode) {
        return StrUtil.isEmpty(reportCode) ? null : reportMapper.selectMetaByCode(reportCode);
    }

    @Override
    public AjReportDO getReportWithContent(Long id, String type) {
        // 按编号取：期间报表被删除（哪怕同编码已重建）就取不到，不会读到另一张报表
        return id == null ? null : reportMapper.selectWithContentById(id, Collections.singletonList(type));
    }

    @Override
    public AjReportDO getReportWithContentByCode(String reportCode, String type) {
        return StrUtil.isEmpty(reportCode) ? null
                : reportMapper.selectWithContentByCode(reportCode, Collections.singletonList(type));
    }

    @Override
    public PageResult<AjReportDO> getReportPage(AjReportPageReqVO pageReqVO, Collection<String> types) {
        return reportMapper.selectPage(pageReqVO, types);
    }

    @Override
    public Integer updateReportContent(Long id, String type, Integer version, AjReportDO updateObj) {
        // 1. 版本号必填：打开设计器时详情返回的版本号，从未保存过内容的报表也有
        if (version == null) {
            throw exception(AJ_REPORT_VERSION_REQUIRED);
        }
        // 2. 更新：版本号一致才保存并加一，与修改基本信息共用同一个版本号
        List<String> types = Collections.singletonList(type);
        if (reportMapper.updateByIdAndTypesAndVersion(id, types, version, updateObj) == 0) {
            throw buildUpdateFailedException(id, types);
        }
        return version + 1;
    }

    @Override
    public void updateReportDownloadCountIncr(String reportCode) {
        // 大屏导出时调用：只对大屏计数，报表不存在时忽略，不动版本号
        reportMapper.updateDownloadCountIncrByCodeAndTypes(reportCode, AjReportTypeEnum.SCREEN_TYPES);
    }

    // ========== 可见范围 ==========

    @Override
    public void validateReportReadable(AjReportDO report) {
        // 只在登录入口调用；匿名分享凭令牌访问，不走这里
        // 1. 打印模板不启用可见范围；范围是全部时不限制
        if (AjReportTypeEnum.PRINT.getType().equals(report.getType())
                || ObjUtil.notEqual(AjReportViewScopeEnum.ASSIGN.getScope(), report.getViewScope())) {
            return;
        }
        // 2. 创建人、管理员、指定的用户
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId != null) {
            if (isCreatorOrAdmin(report, userId) || CollUtil.contains(report.getViewUserIds(), userId)) {
                return;
            }
            // 3. 指定的角色：只认开启的角色，否则角色被禁用后，靠其它角色仍有菜单权限的人还会命中
            if (CollUtil.isNotEmpty(report.getViewRoleIds())) {
                Set<Long> enabledRoleIds = convertSet(roleApi.getRoleList(report.getViewRoleIds()),
                        RoleRespDTO::getId, role -> CommonStatusEnum.isEnable(role.getStatus()));
                if (CollUtil.isNotEmpty(enabledRoleIds)
                        && CollUtil.contains(permissionApi.getUserRoleIdListByRoleIds(enabledRoleIds), userId)) {
                    return;
                }
            }
        }
        throw exception(AJ_REPORT_NO_ACCESS);
    }

    @Override
    public boolean validateReportViewable(AjReportDO report) {
        // 登录看表、取数前调用：没有设计权限的人，调用方取数只限报表登记过的数据集、数据集声明过的参数
        boolean design = securityFrameworkService.hasPermission(AjReportTypeEnum.SCREEN_TYPES.contains(report.getType())
                ? AJ_DASHBOARD_DESIGN : AJ_DOCUMENT_DESIGN);
        if (design || CommonStatusEnum.isEnable(report.getStatus())) { // 关闭的报表只有能设计的人还能看
            validateReportReadable(report);
            return design;
        }
        throw exception(AJ_REPORT_NOT_EXISTS);
    }

    /**
     * 是否创建人、超级管理员或租户管理员；creator 存的是登录用户编号的字符串，为空（初始化、搬迁的数据）时不命中
     */
    private boolean isCreatorOrAdmin(AjReportDO report, Long userId) {
        if (String.valueOf(userId).equals(report.getCreator())) {
            return true;
        }
        Set<String> roleCodes = permissionApi.getEnabledUserRoleCodeList(userId);
        return CollUtil.containsAny(CollUtil.emptyIfNull(roleCodes),
                Arrays.asList(RoleCodeEnum.SUPER_ADMIN.getCode(), RoleCodeEnum.TENANT_ADMIN.getCode()));
    }

    /**
     * 请求是否提交了可见范围：范围值、用户名单、角色名单任一项不为 null 即算提交
     *
     * @param reqVO 保存请求
     * @return 是否提交
     */
    private static boolean hasViewScope(AjReportSaveReqVO reqVO) {
        return ObjUtil.isNotNull(reqVO.getViewScope()) || reqVO.getViewUserIds() != null || reqVO.getViewRoleIds() != null;
    }

    /**
     * 把请求里的可见范围填入：范围是指定时名单按请求原样写入，范围是全部时名单清空
     */
    private static void fillViewScope(AjReportDO report, AjReportSaveReqVO reqVO) {
        // 1. 只传了名单没传范围值：拒绝，不猜是「全部」还是「指定」
        if (reqVO.getViewScope() == null) {
            throw exception(AJ_PARAM_REQUIRED, "可见范围");
        }
        // 2.1 范围是全部：名单清空，请求里带着的名单不生效
        if (!AjReportViewScopeEnum.ASSIGN.getScope().equals(reqVO.getViewScope())) {
            report.setViewScope(AjReportViewScopeEnum.ALL.getScope())
                    .setViewUserIds(new ArrayList<>()).setViewRoleIds(new ArrayList<>());
            return;
        }
        // 2.2 范围是指定：名单原样写入，没传的名单存空
        report.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope())
                .setViewUserIds(ObjUtil.defaultIfNull(reqVO.getViewUserIds(), new ArrayList<>()))
                .setViewRoleIds(ObjUtil.defaultIfNull(reqVO.getViewRoleIds(), new ArrayList<>()));
    }

    /**
     * 可见范围是否有修改：范围值相同、两个名单作为集合分别相同（null 等同空）才算没改
     */
    private static boolean isViewScopeChanged(AjReportDO oldReport, AjReportDO updateObj) {
        return ObjUtil.notEqual(oldReport.getViewScope(), updateObj.getViewScope())
                || !new HashSet<>(CollUtil.emptyIfNull(oldReport.getViewUserIds())).equals(new HashSet<>(updateObj.getViewUserIds()))
                || !new HashSet<>(CollUtil.emptyIfNull(oldReport.getViewRoleIds())).equals(new HashSet<>(updateObj.getViewRoleIds()));
    }

    /**
     * 校验名单里的用户、角色存在且属于当前租户
     */
    @VisibleForTesting
    void validateViewScopeIds(AjReportDO report) {
        if (CollUtil.isNotEmpty(report.getViewUserIds())) {
            adminUserApi.validateUserList(report.getViewUserIds());
        }
        if (CollUtil.isNotEmpty(report.getViewRoleIds())) {
            roleApi.validRoleList(report.getViewRoleIds());
        }
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private AjReportService getSelf() {
        return SpringUtil.getBean(AjReportService.class);
    }

}
