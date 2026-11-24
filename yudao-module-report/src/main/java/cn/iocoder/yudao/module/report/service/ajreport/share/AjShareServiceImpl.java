package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.HexUtil;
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
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_EXCEL_SHARE;

/**
 * AJ 报表分享 Service 实现类（管理端），移植自 AJ-Report 的 ReportShareServiceImpl
 *
 * 与源的差异：
 * 1. 分享的报表类型取自报表目录，不信任请求；创建时按类型校验大屏或 Excel 的分享权限 TODO @AI：这个大家不一样么？
 *    DONE：不一样。源的报表类型取自请求体，大屏、Excel 共用一个分享权限；这里防止伪造类型越权分享，保留
 * 2. 分享码（password，源 share_password）原样存 4 位口令，不再放进 JWT；token_seed 列（源 share_token）存随机令牌种子，延期不重新生成（同源：延期不让已发令牌失效）TODO @AI：这个大家不一样么？
 *    DONE：不一样。源把分享码放进 JWT 存库，这里只存口令和随机种子，访问令牌由 AjShareTokenService 按种子签发；延期行为同源
 * 3. 链接形如 {前端地址}/report/aj/share-link/{分享编码}，拼接后超过原列长度 100 时只存相对路径 TODO @AI：这个大家不一样么？
 *    DONE：不一样。源直接拼接不判断长度，前端地址较长（带上下文路径）时插入失败
 * 4. 有效天数（源 share_valid_type）限制在 0 ~ 3650 天  TODO @AI：这个大家不一样么？DONE：不一样。源不限制，这里由 VO 校验范围
 * TODO @AI：这一行，感觉可以去掉哈；DONE：去掉第 5 条（逻辑删除、编码不复用、延期加锁），见各方法内注释
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjShareServiceImpl implements AjShareService {

    /**
     * 分享链接的相对路径前缀
     */
    static final String SHARE_LINK_PATH = "/report/aj/share-link/";

    /**
     * url 列（源 share_url）的长度
     */
    static final int SHARE_URL_MAX_LENGTH = 100;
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
    @LogRecord(type = AJ_SHARE_TYPE, subType = AJ_SHARE_CREATE_SUB_TYPE, bizNo = "{{#share.id}}",
            success = AJ_SHARE_CREATE_SUCCESS)
    public AjShareCreateRespVO createShare(AjShareCreateReqVO createReqVO) {
        // 1.1 校验报表存在，当前用户有该类型报表的分享权限
        AjReportDO report = reportService.getReportByCode(createReqVO.getReportCode());
        if (report == null) {
            throw exception(AJ_REPORT_NOT_EXISTS);
        }
        validateSharePermission(report);
        // 1.2 校验链接前缀；有效天数由 VO 校验
        String urlPrefix = validateUrlPrefix(createReqVO.getUrlPrefix());

        // 2.1 生成分享码（4 位口令）、令牌种子、有效期
        String password = createReqVO.isPasswordEnabled() ? randomString(PASSWORD_CHARS, PASSWORD_LENGTH) : null;
        AjShareDO share = BeanUtils.toBean(createReqVO, AjShareDO.class, o -> o
                .setExpireTime(calcExpireTime(LocalDateTime.now(), createReqVO.getValidDays()))
                .setTokenSeed(newTokenSeed()).setPassword(password)
                .setReportCode(report.getCode()).setReportName(report.getName()));
        // 2.2 插入分享：分享编码冲突时重试
        insertShare(share, urlPrefix);

        // 3. 记录操作日志上下文；返回的分享码只在这里出现一次
        LogRecordContext.putVariable("share", share);
        return new AjShareCreateRespVO(share.getCode(), share.getUrl(), password, share.getExpireTime());
    }

    /**
     * 插入分享：生成分享编码，冲突时重新生成，最多 {@link #SHARE_CODE_MAX_RETRY} 次
     *
     * @param share     分享，插入后带上编号、分享编码、链接
     * @param urlPrefix 链接前缀，已校验并以 / 结尾
     */
    private void insertShare(AjShareDO share, String urlPrefix) {
        for (int i = 0; i < SHARE_CODE_MAX_RETRY; i++) {
            String shareCode = shareCodeGenerator.get();
            share.setCode(shareCode).setUrl(buildShareUrl(urlPrefix, shareCode));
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
     * 校验当前用户有该报表类型的分享权限：大屏要 {@code AJ_DASHBOARD_SHARE}，Excel 要 {@code AJ_EXCEL_SHARE}
     *
     * @param report 报表，类型取自报表目录
     */
    private void validateSharePermission(AjReportDO report) {
        // 1. 报表类型必须是已知的
        AjReportTypeEnum type = AjReportTypeEnum.of(report.getType());
        if (type == null) {
            throw exception(AJ_REPORT_TYPE_NOT_SUPPORTED, StrUtil.maxLength(report.getType(), 20));
        }
        // 2. 按类型校验分享权限
        String permission = type == AjReportTypeEnum.SCREEN ? AJ_DASHBOARD_SHARE : AJ_EXCEL_SHARE;
        if (!securityFrameworkService.hasPermission(permission)) {
            throw exception(AJ_SHARE_NO_PERMISSION);
        }
    }

    /**
     * 校验前端给的链接前缀：以 http://、https:// 或 / 开头，不含空白和控制字符；末尾补 /
     */
    private static String validateUrlPrefix(String prefix) {
        String trimmed = StrUtil.trim(prefix);
        boolean valid = StrUtil.startWithAny(trimmed, "http://", "https://", "/")
                && trimmed.chars().noneMatch(c -> c <= 0x20 || c == 0x7f);
        if (!valid) {
            throw exception(AJ_SHARE_URL_INVALID);
        }
        return StrUtil.addSuffixIfNot(trimmed, "/");
    }

    /**
     * 前缀 + 分享编码；超过原列长度 100 时只存相对路径
     */
    static String buildShareUrl(String prefix, String shareCode) {
        String url = prefix + shareCode;
        return url.length() > SHARE_URL_MAX_LENGTH ? SHARE_LINK_PATH + shareCode : url;
    }

    /**
     * 过期时间：有效天数 ≤ 0 为永久（2099-01-01），否则在 base 上加相应天数，同源的 DateUtil
     */
    static LocalDateTime calcExpireTime(LocalDateTime base, int validDays) {
        if (validDays <= 0) {
            return LocalDateTime.of(2099, 1, 1, 0, 0, 0);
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

    // TODO @AI：hutool 可以简化么？CANCEL：不换。hutool 的 RandomUtil.randomString 用 ThreadLocalRandom，可预测；分享编码、分享码是访问凭据，要用 SecureRandom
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
        // 1. 校验分享存在（有效天数由 VO 校验）：锁定分享行，并发延期按顺序在上一次的结果上顺延，不会互相覆盖（不需要前端带版本号）
        AjShareDO share = delayReqVO.getId() == null ? null
                : shareMapper.selectOneForUpdate(AjShareDO::getId, delayReqVO.getId());
        if (share == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }

        // 2. 更新过期时间：同源，在原过期时间上顺延；类型为 0 则改为永久
        LocalDateTime base = share.getExpireTime() != null ? share.getExpireTime() : LocalDateTime.now();
        // 不重新生成令牌种子：延期只是延长有效期，已打开页面持有的访问令牌继续可用（原版延期也不让已发令牌失效）
        shareMapper.updateById(BeanUtils.toBean(delayReqVO, AjShareDO.class, o -> o
                .setExpireTime(calcExpireTime(base, delayReqVO.getValidDays()))));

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
        shareMapper.deleteByReportCode(reportCode);
    }

    private AjShareDO validateShareExists(Long id) {
        AjShareDO share = id == null ? null : shareMapper.selectById(id);
        if (share == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }
        return share;
    }

    private AjShareServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
