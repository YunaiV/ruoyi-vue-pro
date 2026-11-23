package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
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
 * 2. 分享码（password，源 share_password）原样存 4 位口令，不再放进 JWT；token_seed 列（源 share_token）存随机令牌种子，延期不重新生成（同源：延期不让已发令牌失效）TODO @AI：这个大家不一样么？
 * 3. 链接形如 {前端地址}/report/aj/share-link/{分享编码}，拼接后超过原列长度 100 时只存相对路径 TODO @AI：这个大家不一样么？
 * 4. 有效天数（源 share_valid_type）限制在 0 ~ {@link #MAX_VALID_DAYS} 天  TODO @AI：这个大家不一样么？
 * 5. 删除为逻辑删除（即撤销）；分享编码含已删除的也不复用；延期锁定分享行，不用版本号 TODO @AI：这一行，感觉可以去掉哈；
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

    // TODO @AI：这个是不是没必要设置噢；
    /**
     * url 列（源 share_url）的长度
     */
    static final int SHARE_URL_MAX_LENGTH = 100;
    // TODO @AI：放到配置类里？
    /**
     * 有效期类型（天数）的上限
     */
    static final int MAX_VALID_DAYS = 3650;

    // TODO @AI：配置类里？
    private static final String SHARE_CODE_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    // TODO @AI：配置类里？
    private static final String PASSWORD_CHARS = "0123456789abcdefghijklmnopqrstuvwxyz";
    // TODO @AI：配置类里？
    private static final int SHARE_CODE_LENGTH = 8;
    // TODO @AI：配置类里？
    private static final int PASSWORD_LENGTH = 4;
    // TODO @AI：配置类里？
    private static final int SHARE_CODE_MAX_RETRY = 5;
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
    // TODO @AI：这个是不是没必要有噢？aj 有么？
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
        // 1.2 校验有效天数、链接前缀
        validateValidDays(createReqVO.getValidDays());
        String urlPrefix = validateUrlPrefix(createReqVO.getUrlPrefix());

        // 2.1 生成分享码（4 位口令）、令牌种子、有效期
        // TODO @AI：beanutils 搞下呢？
        String password = createReqVO.isPasswordEnabled() ? randomString(PASSWORD_CHARS, PASSWORD_LENGTH) : null;
        AjShareDO share = new AjShareDO().setValidDays(createReqVO.getValidDays())
                .setExpireTime(calcExpireTime(LocalDateTime.now(), createReqVO.getValidDays()))
                .setTokenSeed(newTokenSeed()).setPassword(password)
                .setReportCode(report.getCode()).setReportName(report.getName());
        // 2.2 插入分享：分享编码冲突时重试
        // TODO @AI：抽成一个单独的方法？更干净点？
        for (int i = 0; ; i++) {
            String shareCode = shareCodeGenerator.get();
            share.setCode(shareCode).setUrl(buildShareUrl(urlPrefix, shareCode));
            // 查重包含已删除的分享：分享编码不复用，撤销的链接不会被新分享“复活”
            if (shareMapper.selectCountByCodeIncludeDeleted(shareCode) == 0) {
                try {
                    shareMapper.insert(share);
                    break;
                } catch (DuplicateKeyException ex) {
                    // 并发撞码：code 唯一索引兜底，重新生成
                    share.setId(null);
                }
            }
            if (i + 1 >= SHARE_CODE_MAX_RETRY) {
                throw exception(AJ_SHARE_CODE_GENERATE_FAILED);
            }
        }

        // 3. 记录操作日志上下文；返回的分享码只在这里出现一次
        LogRecordContext.putVariable("share", share);
        return new AjShareCreateRespVO(share.getCode(), share.getUrl(), password, share.getExpireTime());
    }

    // TODO @AI：为什么不 vo validator 校验？
    // TODO @AI：方法注释；方法内注释；
    private void validateSharePermission(AjReportDO report) {
        AjReportTypeEnum type = AjReportTypeEnum.of(report.getType());
        if (type == null) {
            throw exception(AJ_REPORT_TYPE_NOT_SUPPORTED, StrUtil.maxLength(report.getType(), 20));
        }
        String permission = type == AjReportTypeEnum.SCREEN ? AJ_DASHBOARD_SHARE : AJ_EXCEL_SHARE;
        if (!securityFrameworkService.hasPermission(permission)) {
            throw exception(AJ_SHARE_NO_PERMISSION);
        }
    }

    // TODO @AI：为什么不 vo validator 校验？
    private static void validateValidDays(Integer validDays) {
        if (validDays == null || validDays < 0 || validDays > MAX_VALID_DAYS) {
            throw exception(AJ_SHARE_VALID_DAYS_INVALID);
        }
    }

    /**
     * 校验前端给的链接前缀：以 http://、https:// 或 / 开头，不含空白和控制字符；末尾补 /
     */
    // TODO @AI：是不是应该某个 utils 去掉件呀？
    private static String validateUrlPrefix(String prefix) {
        String trimmed = StrUtil.trim(prefix);
        boolean valid = StrUtil.isNotEmpty(trimmed)
                && (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("/"))
                && trimmed.chars().noneMatch(c -> c <= 0x20 || c == 0x7f);
        if (!valid) {
            throw exception(AJ_SHARE_URL_INVALID);
        }
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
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

    // TODO @AI：hutool 可以简化么？
    private static String newTokenSeed() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    // TODO @AI：hutool 可以简化么？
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
        // 1.1 校验有效天数
        validateValidDays(delayReqVO.getValidDays());
        // 1.2 校验分享存在：锁定分享行，并发延期按顺序在上一次的结果上顺延，不会互相覆盖（不需要前端带版本号）
        AjShareDO share = delayReqVO.getId() == null ? null
                : shareMapper.selectOneForUpdate(AjShareDO::getId, delayReqVO.getId());
        if (share == null) {
            throw exception(AJ_SHARE_NOT_EXISTS);
        }

        // 2. 更新过期时间：同源，在原过期时间上顺延；类型为 0 则改为永久
        LocalDateTime base = share.getExpireTime() != null ? share.getExpireTime() : LocalDateTime.now();
        // 不重新生成令牌种子：延期只是延长有效期，已打开页面持有的访问令牌继续可用（原版延期也不让已发令牌失效）
        // TODO @AI：beanutils tobean？
        shareMapper.updateById(new AjShareDO().setId(share.getId()).setValidDays(delayReqVO.getValidDays())
                .setExpireTime(calcExpireTime(base, delayReqVO.getValidDays())));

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
