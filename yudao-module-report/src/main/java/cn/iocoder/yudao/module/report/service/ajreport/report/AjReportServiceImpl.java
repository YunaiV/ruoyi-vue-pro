package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;

/**
 * AJ 报表目录 Service 实现类，移植自 AJ-Report 的 ReportServiceImpl
 *
 * 与源的差异：
 * 1. 删除报表为逻辑删除；连带删除该报表编码的大屏、Excel 内容和全部分享，防止同编码重建后旧内容、旧分享指向新报表
 *    TODO @AI：这个关系大么？DONE：关系不大，去掉括号里的「均为逻辑删除、同一事务」，事务见 deleteReport 的 @Transactional，删除范围见接口注释
 *    TODO @AI：去掉；DONE：去掉「编码唯一由应用层校验」一条
 * 2. 修改带乐观锁；编码、类型不可修改 TODO @AI：aj 可以改类型？DONE：不可以。AJ-Report 前端编辑时报表类型 disableOnEdit，这里后端同样拒绝
 * 3. 下载次数在数据库里原子加一，不走乐观锁（源为读后改，且第一次下载不计数）
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjReportServiceImpl implements AjReportService {

    // TODO @AI：跨模块，必须使用对方的 service 噢。。。DONE：大屏、Excel、分享的删除和复制改调各自 Service；它们反过来依赖本 Service，所以延迟注入
    @Resource
    private AjReportMapper reportMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AjDashboardService dashboardService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AjExcelService excelService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AjShareService shareService;

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_CREATE_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_CREATE_SUCCESS)
    public Long createReport(AjReportSaveReqVO createReqVO) {
        // 1. 校验编码唯一；类型由 VO 的 @InEnum 校验
        validateReportCodeUnique(createReqVO.getCode());

        // 2. 插入报表
        // TODO @AI：beanutils tobean；其它类似也检查下；DONE：改用 BeanUtils.toBean；复制、大屏、Excel、数据集复制里的 DO 也一并改了
        // TODO @AI：去掉 ObjUtil.defaultIfNull(；前端必须传递状态！其它类似于也看看噢；DONE：状态在 VO 上 @NotNull，前端表单默认开启；其它 Service 没有同类兜底
        AjReportDO report = BeanUtils.toBean(createReqVO, AjReportDO.class, o -> o.setId(null).setVersion(null)
                .setDownloadCount(0L));
        reportMapper.insert(report);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
        return report.getId();
    }

    @Override
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = AJ_REPORT_UPDATE_SUCCESS)
    public void updateReport(AjReportSaveReqVO updateReqVO) {
        // 1. 校验存在、版本号必填；编码、类型不可修改
        AjReportDO oldReport = validateReportExists(updateReqVO.getId());
        if (updateReqVO.getVersion() == null) {
            throw exception(AJ_REPORT_VERSION_REQUIRED);
        }
        if (ObjUtil.notEqual(oldReport.getCode(), updateReqVO.getCode())
                || ObjUtil.notEqual(oldReport.getType(), updateReqVO.getType())) {
            throw exception(AJ_REPORT_IMMUTABLE);
        }

        // 2. 更新报表：带乐观锁，版本号不一致时不更新；可清空的字段为空时存空串（updateById 会跳过 null）
        // TODO @AI：beanutils 噢；DONE
        AjReportDO updateObj = BeanUtils.toBean(updateReqVO, AjReportDO.class, o -> o
                .setGroupName(StrUtil.nullToEmpty(o.getGroupName()))
                .setPicUrl(StrUtil.nullToEmpty(o.getPicUrl()))
                .setDescription(StrUtil.nullToEmpty(o.getDescription()))
                .setAuthor(StrUtil.nullToEmpty(o.getAuthor())));
        if (reportMapper.updateById(updateObj) == 0) {
            throw exception(AJ_DATA_VERSION_CONFLICT);
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", oldReport.setName(updateReqVO.getName()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_REPORT_DELETE_SUCCESS)
    public void deleteReport(Long id) {
        // 1. 校验存在
        AjReportDO report = validateReportExists(id);

        // 2.1 删除报表内容：按类型删除大屏主表与组件，或 Excel 内容
        AjReportTypeEnum type = AjReportTypeEnum.of(report.getType());
        if (type == AjReportTypeEnum.SCREEN) {
            dashboardService.deleteDashboardByReportCode(report.getCode());
        } else if (type == AjReportTypeEnum.EXCEL) {
            excelService.deleteExcelByReportCode(report.getCode());
        }
        // 2.2 删除分享：与源不同，连带删除该编码的全部分享，防止同编码重建后旧分享、旧令牌指向新报表
        shareService.deleteShareListByReportCode(report.getCode());
        // 2.3 删除报表（逻辑删除）
        reportMapper.deleteById(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", report);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReportList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteReport(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_REPORT_TYPE, subType = AJ_REPORT_COPY_SUB_TYPE, bizNo = "{{#report.id}}",
            success = AJ_REPORT_COPY_SUCCESS)
    public Long copyReport(AjReportCopyReqVO copyReqVO) {
        // 1. 校验源报表存在、新编码唯一
        AjReportDO source = validateReportExists(copyReqVO.getId());
        validateReportCodeUnique(copyReqVO.getCode());

        // 2.1 复制报表：只复制业务字段（含下载次数、状态，与一期一致）；编号、版本号、审计字段由新增重新生成
        // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；DONE
        AjReportDO copy = BeanUtils.toBean(source, AjReportDO.class, o -> o.setId(null).setVersion(null)
                .setName(copyReqVO.getName()).setCode(copyReqVO.getCode()));
        copy.clean();
        reportMapper.insert(copy);
        // 2.2 复制报表内容：大屏主表与组件，或 Excel 内容
        // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；DONE：见 AjDashboardServiceImpl#copyDashboard
        // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；DONE：同上
        // TODO @AI：CollUtil 判断空；DONE：见 copyDashboard
        // TODO @AI：beanutils；其它类似 DO 创建的，也没用这个，也处理下噢；DONE：见 AjExcelServiceImpl#copyExcel
        AjReportTypeEnum type = AjReportTypeEnum.of(source.getType());
        if (type == AjReportTypeEnum.SCREEN) {
            dashboardService.copyDashboard(source.getCode(), copy.getCode());
        } else if (type == AjReportTypeEnum.EXCEL) {
            excelService.copyExcel(source.getCode(), copy.getCode());
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("report", copy);
        LogRecordContext.putVariable("sourceReportCode", source.getCode());
        return copy.getId();
    }

    private AjReportDO validateReportExists(Long id) {
        AjReportDO report = id == null ? null : reportMapper.selectById(id);
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        return report;
    }

    private void validateReportCodeUnique(String reportCode) {
        if (reportMapper.selectByCode(reportCode) != null) {
            throw exception(AJ_REPORT_CODE_DUPLICATE);
        }
    }

    @Override
    public AjReportDO getReport(Long id) {
        return reportMapper.selectById(id);
    }

    @Override
    public AjReportDO getReportByCode(String reportCode) {
        return StrUtil.isEmpty(reportCode) ? null : reportMapper.selectByCode(reportCode);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY) // 不在事务内时直接报错，避免锁随语句结束就释放
    public AjReportDO getReportByCodeForUpdate(String reportCode) {
        return StrUtil.isEmpty(reportCode) ? null : reportMapper.selectOneForUpdate(AjReportDO::getCode, reportCode);
    }

    @Override
    public PageResult<AjReportDO> getReportPage(AjReportPageReqVO pageReqVO) {
        return reportMapper.selectPage(pageReqVO);
    }

    @Override
    public void increaseDownloadCount(String reportCode) {
        reportMapper.updateDownloadCountIncr(reportCode);
    }

    // TODO @AI：这个放在尾部，其它也是看看噢。DONE：移到类尾部；AjShareServiceImpl#getSelf 已在尾部
    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private AjReportServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
