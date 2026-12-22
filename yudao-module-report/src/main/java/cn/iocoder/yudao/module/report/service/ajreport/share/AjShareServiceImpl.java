package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_SHARE;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_PRINT_SHARE;

/**
 * AJ 报表分享 Service 实现类（管理端），移植自 AJ-Report 的 ReportShareServiceImpl
 *
 * 与 AJ 原版的差异：
 * 1. 分享的报表类型取自报表目录，不信任请求；创建时按功能域校验大屏、文档（Excel、Word、PDF）或打印模板的分享权限，并把类型存进分享记录（report_type），之后不变
 *    为什么不对齐？源只有一个分享管理权限，类型只用来拼链接；这里按类型分别授权，类型取自请求就能绕过校验
 * 2. 分享码（password，源 share_password）原样存口令：随机 4 位，或创建时自定义的 4 ~ 10 位字母数字（上游跟进 UP-F31）；token_seed 列（源 share_token）存随机令牌种子，
 *    访问令牌由 {@link AjShareAccessServiceImpl} 按种子签发；延期不重新生成种子，同源不让已发令牌失效
 *    为什么不对齐？源把分享码放进 JWT 存库，这里库里只存口令和种子，不存令牌本身
 * 3. 链接（源 share_url，完整地址）只存应用内路径 /report/aj/share-link/{分享编码}，不含域名和前端部署路径
 *    为什么不对齐？源存前端传来的完整地址；这里由后端按固定路径生成，展示、复制时由前端按当前站点和路由部署路径补全，换域名、子路径后仍可用
 * 4. 有效天数（源 share_valid_type）限制在 0 ~ 3650 天
 *    为什么不对齐？源不限制；有效天数可在宿主字典里新增，后端兜底，避免超大天数算出超出数据库日期范围的过期时间
 * 5. 延期同源只在原过期时间上顺延、不改有效天数；两处避免出现异常的永久分享：已经永久的分享延期后仍是永久（源顺延到 2099 年之后），
 *    延期 0 天（改为永久）时有效天数同步为 0（源保留原天数，列表仍显示 N 天）
 *    为什么不对齐？源的永久分享会被顺延到 2099 年之后，改为永久后列表仍显示原天数
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjShareServiceImpl implements AjShareService {

    /**
     * 分享编码的字符集
     */
    private static final String SHARE_CODE_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    /**
     * 分享码（口令）的字符集
     */
    private static final String PASSWORD_CHARS = "0123456789abcdefghijklmnopqrstuvwxyz";
    /**
     * 分享编码的长度
     */
    private static final int SHARE_CODE_LENGTH = 8;
    /**
     * 分享码（口令）的长度
     */
    private static final int PASSWORD_LENGTH = 4;
    /**
     * 分享链接的应用内路径前缀，与前端路由 ReportAjShareLink 一致
     */
    static final String SHARE_LINK_PATH = "/report/aj/share-link/";
    /**
     * 永久有效的过期时间，同源的 DateUtil
     */
    static final LocalDateTime PERMANENT_EXPIRE_TIME = LocalDateTime.of(2099, 1, 1, 0, 0, 0);
    /**
     * 分享编码撞码时的最多生成次数
     */
    private static final int SHARE_CODE_MAX_RETRY = 5;
    /**
     * 生成分享编码、分享码、令牌种子用的安全随机数
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private AjShareMapper shareMapper;

    @Resource
    private AjReportService reportService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    /**
     * 分享编码生成器；单元测试替换它来模拟撞码
     */
    private Supplier<String> shareCodeGenerator = () -> randomString(SHARE_CODE_CHARS, SHARE_CODE_LENGTH);

    void setShareCodeGenerator(Supplier<String> shareCodeGenerator) {
        this.shareCodeGenerator = shareCodeGenerator;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_SHARE_TYPE, subType = AJ_SHARE_CREATE_SUB_TYPE, bizNo = "{{#share.id}}",
            success = AJ_SHARE_CREATE_SUCCESS)
    public AjShareCreateRespVO createShare(AjShareCreateReqVO createReqVO) {
        // 1.1 按编码读当前报表
        AjReportDO report = reportService.getReportByCode(createReqVO.getReportCode());
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        // 1.2 校验当前用户有该类型的分享权限、在报表的可见范围内
        validateSharePermission(report);
        reportService.validateReportReadable(report);

        // 2.1 生成分享码（口令：自定义的，或随机 4 位）、令牌种子、有效期；分享码与分享编码（链接）各自独立，链接仍随机生成
        String password = createReqVO.isPasswordEnabled()
                ? StrUtil.blankToDefault(createReqVO.getPassword(), randomString(PASSWORD_CHARS, PASSWORD_LENGTH)) : null;
        AjShareDO share = BeanUtils.toBean(createReqVO, AjShareDO.class, o -> o
                .setExpireTime(calcExpireTime(LocalDateTime.now(), createReqVO.getValidDays()))
                .setTokenSeed(newTokenSeed()).setPassword(password)
                .setReportCode(report.getCode()).setReportType(report.getType()).setReportName(report.getName()));
        // 2.2 插入分享：分享编码冲突时重试
        insertShare(share);

        // 3. 记录操作日志上下文；返回的分享码只在这里出现一次
        LogRecordContext.putVariable("share", share);
        return new AjShareCreateRespVO(share.getCode(), share.getUrl(), password, share.getExpireTime());
    }

    /**
     * 插入分享：生成分享编码，冲突时重新生成，最多 {@link #SHARE_CODE_MAX_RETRY} 次
     *
     * @param share 分享，插入后带上编号、分享编码、链接
     */
    private void insertShare(AjShareDO share) {
        for (int i = 0; i < SHARE_CODE_MAX_RETRY; i++) {
            String shareCode = shareCodeGenerator.get();
            share.setCode(shareCode).setUrl(SHARE_LINK_PATH + shareCode);
            // 1. 查重包含已删除的分享：分享编码不复用，撤销的链接不会被新分享“复活”
            if (shareMapper.selectCountByCodeIncludeDeleted(shareCode) > 0) {
                continue;
            }
            // 2. 插入；并发撞码时由 code 唯一索引兜底，重新生成
            try {
                shareMapper.insert(share);
                return;
            } catch (DuplicateKeyException ex) {
                share.setId(null);
            }
        }
        throw exception(AJ_SHARE_CODE_GENERATE_FAILED);
    }

    /**
     * 校验当前用户有该报表所属功能域的分享权限：大屏要 {@code AJ_DASHBOARD_SHARE}，打印模板要 {@code AJ_PRINT_SHARE}，
     * Excel、Word、PDF 要 {@code AJ_DOCUMENT_SHARE}；各功能域只认自己的分享权限
     *
     * @param report 报表，类型取自报表目录
     */
    @VisibleForTesting
    void validateSharePermission(AjReportDO report) {
        // 按功能域校验分享权限：大屏域、打印域、文档域各认自己的；全部类型都可以分享
        String permission = AjReportTypeEnum.SCREEN_TYPES.contains(report.getType()) ? AJ_DASHBOARD_SHARE
                : AjReportTypeEnum.PRINT_TYPES.contains(report.getType()) ? AJ_PRINT_SHARE : AJ_DOCUMENT_SHARE;
        if (!securityFrameworkService.hasPermission(permission)) {
            throw exception(AJ_SHARE_NO_PERMISSION);
        }
    }

    /**
     * 过期时间：有效天数 ≤ 0 为永久（2099-01-01），否则在 base 上加相应天数，同源的 DateUtil
     */
    static LocalDateTime calcExpireTime(LocalDateTime base, int validDays) {
        if (validDays <= 0) {
            return PERMANENT_EXPIRE_TIME;
        }
        return base.plusDays(validDays);
    }

    /**
     * 令牌种子：32 字节安全随机数的十六进制串
     */
    private static String newTokenSeed() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return HexUtil.encodeHexStr(bytes);
    }

    /**
     * 生成随机字符串：分享编码、分享码是访问凭据，用 SecureRandom（hutool 的 RandomUtil.randomString 用 ThreadLocalRandom，可预测）
     */
    private static String randomString(String chars, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
    }

    @Override
    public PageResult<AjShareDO> getSharePage(AjSharePageReqVO pageReqVO) {
        return shareMapper.selectPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_SHARE_TYPE, subType = AJ_SHARE_DELAY_SUB_TYPE, bizNo = "{{#delayReqVO.id}}",
            success = AJ_SHARE_DELAY_SUCCESS)
    public void delayShare(AjShareDelayReqVO delayReqVO) {
        // 1.1 校验分享存在（有效天数由 VO 校验）：这里不加锁，只用来找到报表
        AjShareDO share = delayReqVO.getId() == null ? null : shareMapper.selectById(delayReqVO.getId());
        if (share == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }
        // 1.2 读当前报表，校验当前用户在报表的可见范围内；报表已删除时它的分享已一并撤销，按分享不存在处理
        AjReportDO report = reportService.getReportByCode(share.getReportCode());
        if (report == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }
        reportService.validateReportReadable(report);
        // 1.3 再锁定分享行并重读：并发延期按顺序在上一次的结果上顺延，不会互相覆盖（不需要前端带版本号）
        share = shareMapper.selectOneForUpdate(AjShareDO::getId, delayReqVO.getId());
        if (share == null || ObjUtil.notEqual(share.getReportCode(), report.getCode())) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }

        // 2. 更新过期时间：同源，在原过期时间上顺延（已过期的也不从现在重算），只改过期时间，有效天数（创建时选的类型）不变；
        //    已经永久的分享延期后仍是永久；延期 0 天改为永久，有效天数同步为 0
        // 不重新生成令牌种子：延期只是延长有效期，已打开页面持有的访问令牌继续可用（原版延期也不让已发令牌失效）
        LocalDateTime base = share.getExpireTime() != null ? share.getExpireTime() : LocalDateTime.now();
        AjShareDO updateObj = new AjShareDO().setId(share.getId());
        if (delayReqVO.getValidDays() <= 0) {
            updateObj.setExpireTime(PERMANENT_EXPIRE_TIME).setValidDays(0);
        } else {
            updateObj.setExpireTime(base.isBefore(PERMANENT_EXPIRE_TIME) ? base.plusDays(delayReqVO.getValidDays()) : base);
        }
        shareMapper.updateById(updateObj);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("share", share);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = AJ_SHARE_TYPE, subType = AJ_SHARE_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = AJ_SHARE_DELETE_SUCCESS)
    public void deleteShare(Long id) {
        // 1. 校验存在
        AjShareDO share = validateShareExists(id);

        // 2. 删除分享：逻辑删除即撤销，匿名访问每次都重新查库，已签发的访问令牌在下一次请求时失效
        shareMapper.deleteById(id);

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("share", share);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteShareList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        ids.forEach(id -> getSelf().deleteShare(id));
    }

    @Override
    public void deleteShareListByReportCode(String reportCode) {
        shareMapper.deleteListByReportCode(reportCode);
    }

    /**
     * 校验分享存在
     *
     * @param id 分享编号，为空时按不存在处理
     * @return 分享
     */
    @VisibleForTesting
    AjShareDO validateShareExists(Long id) {
        AjShareDO share = id == null ? null : shareMapper.selectById(id);
        if (share == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }
        return share;
    }

    /**
     * 获得自身的代理对象，解决类内调用时 AOP 不生效的问题
     *
     * @return 自己
     */
    private AjShareService getSelf() {
        return SpringUtil.getBean(AjShareService.class);
    }

}
