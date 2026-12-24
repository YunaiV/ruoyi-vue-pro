package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSigner;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 报表分享 Service 实现类（匿名访问端）
 *
 * 安全约定：
 * 1. 每次匿名请求都重新查库校验，任何一项不满足统一返回 {@code AJ_SHARE_LINK_INVALID}，不区分原因
 * 2. 分享码用常量时间比较；输错次数在 Redis 里按分享编码计数，超限后锁定
 * 3. 大屏取数的数据集必须是该报表已保存组件引用的数据集
 * 4. 取数按匿名处理：数据集的登录用户变量为空，不采用请求里碰巧带着的宿主登录身份，也不接受请求伪造的同名参数；
 *    请求参数只保留数据集声明的参数和分页参数（AjDataSetServiceImpl#filterShareContext）
 * 5. 租户只按库里的分享记录定位，不采用请求头里的租户编号；租户禁用、过期时同样返回「链接已失效」，不透露租户信息
 *
 * 访问令牌是 Hutool JWT（HS256）。载荷：
 * shareId、shareCode、reportCode、reportId（report_aj_report.id）、seed（分享记录 token_seed 列的 SHA-256 前
 * {@value #SEED_DIGEST_LENGTH} 位）、签发时间、过期时间。令牌只证明「通过了分享码校验」，每次请求仍须重新查库
 *
 * 签名密钥：配置了 {@code yudao.report.ajreport.share.token-secret} 时用它；没有配置时，用每条分享私有的随机
 * token_seed 派生（见 {@link #buildJWTSigner(String)}），同一个库的各节点、重启前后一致，不同分享的令牌互不认可。
 * 校验时先按令牌里的 shareId 精确查出分享（这时 shareId 还没认证，只用于定位），取它的种子校验签名，通过后才采用载荷
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AjShareAccessServiceImpl implements AjShareAccessService {

    /**
     * 种子摘要的长度（十六进制字符数）
     */
    static final int SEED_DIGEST_LENGTH = 32;

    /**
     * 令牌载荷：分享编号
     */
    private static final String CLAIM_SHARE_ID = "shareId";
    /**
     * 令牌载荷：分享编码
     */
    private static final String CLAIM_SHARE_CODE = "shareCode";
    /**
     * 令牌载荷：报表编码
     */
    private static final String CLAIM_REPORT_CODE = "reportCode";
    /**
     * 令牌载荷：报表编号
     */
    private static final String CLAIM_REPORT_ID = "reportId";
    /**
     * 令牌载荷：分享记录 token_seed 的摘要，校验时与库里的种子比对
     */
    private static final String CLAIM_SEED = "seed";

    @Resource
    private AjShareMapper shareMapper;

    @Resource
    private AjShareVerifyRedisDAO shareVerifyRedisDAO;

    @Resource
    private AjReportService reportService;
    @Resource
    private AjDashboardService dashboardService;

    @Resource
    private AjReportProperties properties;

    /**
     * 宿主关闭多租户（yudao.tenant.enable = false）时没有该 Bean，此时不校验租户
     */
    @Autowired(required = false)
    private TenantFrameworkService tenantFrameworkService;

    @Override
    public AjShareInfoRespVO getShareInfo(String shareCode) {
        AjShareDO share = getAvailableShare(shareCode);
        AjReportDO report = getAvailableReport(share);
        return new AjShareInfoRespVO(report.getType(), report.getName(),
                StrUtil.isNotEmpty(share.getPassword()));
    }

    @Override
    public AjShareVerifyRespVO verifyShare(AjShareVerifyReqVO reqVO) {
        // 1. 校验分享、报表可用
        AjShareDO share = getAvailableShare(reqVO.getCode());
        AjReportDO report = getAvailableReport(share);

        // 2. 校验分享码：有分享码才校验，先看是否已锁定，再常量时间比较
        if (StrUtil.isNotEmpty(share.getPassword())) {
            int maxFailures = properties.getShare().getVerifyMaxFailures();
            if (shareVerifyRedisDAO.getFailureCount(share.getCode()) >= maxFailures) {
                throw exception(AJ_SHARE_VERIFY_LOCKED); // 锁定期间，即使分享码正确也拒绝
            }
            if (!constantTimeEquals(share.getPassword(), reqVO.getPassword())) {
                long failures = shareVerifyRedisDAO.updateFailureCountIncr(share.getCode(), maxFailures,
                        properties.getShare().getVerifyLockSeconds());
                throw exception(failures >= maxFailures ? AJ_SHARE_VERIFY_LOCKED : AJ_SHARE_VERIFY_FAILED);
            }
            shareVerifyRedisDAO.deleteFailureCount(share.getCode());
        }

        // 3. 签发访问令牌：不晚于分享本身的过期时间
        long ttl = resolveTtlSeconds(share);
        if (ttl <= 0) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return new AjShareVerifyRespVO(createAccessToken(share, report.getId(), ttl), ttl);
    }

    @Override
    public AjReportDO validateAccess(String accessToken, String expectedReportType) {
        return validateAccessByReportTypes(accessToken, Collections.singletonList(expectedReportType));
    }

    @Override
    public AjReportDO validateDocumentAccess(String accessToken) {
        return validateAccessByReportTypes(accessToken, AjReportTypeEnum.DOCUMENT_TYPES);
    }

    /**
     * 校验访问令牌：签名、分享与报表仍可用，且与令牌记录的分享、报表一致
     *
     * 任一项不满足都抛同一个「链接无效」，不区分原因，避免泄露分享是否存在
     *
     * @param accessToken 访问令牌
     * @param expectedReportTypes 本接口接受的报表类型
     * @return 分享的报表
     */
    @VisibleForTesting
    AjReportDO validateAccessByReportTypes(String accessToken, Collection<String> expectedReportTypes) {
        // 1. 按令牌里的 shareId 查出当前租户的分享，用它的种子校验签名、解析访问令牌
        Long shareId = getUnverifiedShareId(accessToken);
        AjShareDO share = shareId == null ? null : shareMapper.selectById(shareId);
        AccessTokenPayload payload = share == null ? null : parseAccessToken(accessToken, share.getTokenSeed());
        if (payload == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }

        // 2.1 校验分享仍可用，且与令牌一致
        if (!isShareAvailable(share)
                || ObjUtil.notEqual(share.getCode(), payload.getShareCode())
                || ObjUtil.notEqual(share.getReportCode(), payload.getReportCode())
                || !constantTimeEquals(digestSeed(share.getTokenSeed()), payload.getSeed())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        // 2.2 校验报表仍可用（类型等于分享创建时的类型），且与令牌、期望类型一致
        AjReportDO report = getAvailableReport(share);
        if (ObjUtil.notEqual(report.getId(), payload.getReportId())
                || !expectedReportTypes.contains(report.getType())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return report;
    }

    @Override
    public AjDashboardDesignRespVO getDashboard(String accessToken) {
        AjReportDO report = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        return dashboardService.getDashboardForShare(report.getId());
    }

    @Override
    public List<Map<String, Object>> getDashboardData(String accessToken, AjDashboardGetDataReqVO reqVO) {
        // 1. 校验访问令牌、数据集范围
        validateDashboardDataAccess(accessToken, reqVO);

        // 2. 取数：时间轴补全的点数有上限
        return dashboardService.getChartDataListForShare(reqVO);
    }

    @Override
    public PageResult<Map<String, Object>> getDashboardDataPage(String accessToken, AjDashboardGetDataReqVO reqVO) {
        // 1. 校验访问令牌、数据集范围
        validateDashboardDataAccess(accessToken, reqVO);

        // 2. 表格组件分页取数
        return dashboardService.getChartDataPageForShare(reqVO);
    }

    /**
     * 校验匿名大屏取数：访问令牌对应一个有效的大屏分享，数据集必须是这张大屏登记过的（保存设计时由组件推导）
     */
    @VisibleForTesting
    void validateDashboardDataAccess(String accessToken, AjDashboardGetDataReqVO reqVO) {
        // 1. 校验访问令牌
        AjReportDO report = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        // 2. 校验数据集：用校验令牌时读到的那一行的登记，不再按编码另查
        if (reqVO.getSetCode() == null || !CollUtil.contains(report.getSetCodes(), reqVO.getSetCode())) {
            throw exception(AJ_SHARE_DATA_SET_NOT_ALLOWED);
        }
    }

    /**
     * 按分享编码取可用的分享：存在（未逻辑删除）、未过期；否则统一抛「链接已失效」
     */
    private AjShareDO getAvailableShare(String shareCode) {
        AjShareDO share = StrUtil.isEmpty(shareCode) ? null : shareMapper.selectByCode(shareCode);
        if (!isShareAvailable(share)) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return share;
    }

    /**
     * 分享没有启停状态：已删除（撤销）的查不到，即为 null；只需再判断是否过期
     */
    private static boolean isShareAvailable(AjShareDO share) {
        return share != null
                && share.getExpireTime() != null && share.getExpireTime().isAfter(LocalDateTime.now());
    }

    /**
     * 取分享对应的可用报表：同编码的报表存在、启用，且类型等于分享创建时记录的类型；否则统一抛「链接已失效」
     *
     * 分享记录没有类型（升级前创建的旧分享）时不可访问，不按当前报表的类型补绑定。
     * 报表经 AjReportService 删除时它的分享已一并撤销，同编码重建后旧链接查不到分享；
     * 已签发的令牌另按报表编号校验（见 {@link #validateAccessByReportTypes}），是不依赖撤销的底层防线
     */
    private AjReportDO getAvailableReport(AjShareDO share) {
        AjReportDO report = reportService.getReportByCode(share.getReportCode());
        if (report == null || !CommonStatusEnum.isEnable(report.getStatus())
                || StrUtil.isEmpty(share.getReportType()) || ObjUtil.notEqual(report.getType(), share.getReportType())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return report;
    }

    /**
     * 按固定时间比较两个字符串，避免按比较耗时猜出令牌种子
     *
     * @param expected 期望值，null 按空串处理
     * @param actual 实际值，null 按空串处理
     * @return 是否相等
     */
    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(StrUtil.nullToEmpty(expected).getBytes(StandardCharsets.UTF_8),
                StrUtil.nullToEmpty(actual).getBytes(StandardCharsets.UTF_8));
    }

    // ========== 访问令牌 ==========

    /**
     * 访问令牌的载荷
     */
    @Data
    @AllArgsConstructor
    private static class AccessTokenPayload {

        /**
         * 分享编号，关联 {@link AjShareDO#getId()}
         */
        private Long shareId;
        /**
         * 分享编码，关联 {@link AjShareDO#getCode()}；访问时与编号一起比对库里的分享
         */
        private String shareCode;
        /**
         * 报表编码
         */
        private String reportCode;
        /**
         * 报表目录编号：同编码的报表删除后重建，编号不同，旧令牌随之失效
         */
        private Long reportId;
        /**
         * 种子摘要：分享记录 token_seed 的 SHA-256 前 {@value #SEED_DIGEST_LENGTH} 位，见 {@link #digestSeed(String)}
         */
        private String seed;

    }

    /**
     * 计算访问令牌的有效期：不超过配置的令牌有效期，也不超过分享本身的剩余有效期
     *
     * @param share 分享记录
     * @return 访问令牌的有效秒数：配置的令牌有效期与分享剩余有效期的较小值；分享已过期时 ≤ 0
     */
    private long resolveTtlSeconds(AjShareDO share) {
        long remaining = share.getExpireTime() == null ? 0
                : Duration.between(LocalDateTime.now(), share.getExpireTime()).getSeconds();
        return Math.min(properties.getShare().getAccessTokenTtlSeconds(), remaining);
    }

    /**
     * 签发访问令牌
     *
     * @param share      分享记录
     * @param reportId   报表目录编号
     * @param ttlSeconds 有效秒数，见 {@link #resolveTtlSeconds(AjShareDO)}
     * @return 访问令牌
     */
    String createAccessToken(AjShareDO share, Long reportId, long ttlSeconds) {
        // 未配置全局密钥、且历史或异常记录的种子为空时，无法签名，按链接失效处理
        JWTSigner signer = buildJWTSigner(share.getTokenSeed());
        if (signer == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        Date now = new Date();
        return JWT.create()
                .setPayload(CLAIM_SHARE_ID, share.getId())
                .setPayload(CLAIM_SHARE_CODE, share.getCode())
                .setPayload(CLAIM_REPORT_CODE, share.getReportCode())
                .setPayload(CLAIM_REPORT_ID, reportId)
                .setPayload(CLAIM_SEED, digestSeed(share.getTokenSeed()))
                .setIssuedAt(now)
                .setExpiresAt(new Date(now.getTime() + ttlSeconds * 1000))
                .setSigner(signer)
                .sign();
    }

    /**
     * 不校验签名，读取令牌里的 shareId：只用于精确定位分享记录，取到它的种子后再校验签名，不能当作已认证的值
     *
     * @param token 访问令牌
     * @return 分享编号；令牌为空、格式错误时返回 null
     */
    private static Long getUnverifiedShareId(String token) {
        if (StrUtil.isBlank(token)) {
            return null;
        }
        try {
            Object shareId = JWT.of(token).getPayload(CLAIM_SHARE_ID);
            return Convert.toLong(shareId);
        } catch (RuntimeException ex) {
            // 格式错误一律视为无效
            return null;
        }
    }

    /**
     * 校验签名、算法和有效期，并解析载荷
     *
     * @param token 访问令牌
     * @param tokenSeed 令牌里 shareId 对应分享的 token_seed，未配置全局密钥时用于派生签名密钥
     * @return 载荷；令牌为空、被篡改、算法不符、已过期、载荷不全时返回 null
     */
    private AccessTokenPayload parseAccessToken(String token, String tokenSeed) {
        JWTSigner signer = buildJWTSigner(tokenSeed);
        if (StrUtil.isBlank(token) || signer == null) {
            return null;
        }
        try {
            JWTValidator.of(token).validateAlgorithm(signer).validateDate(new Date());
            JWT jwt = JWT.of(token);
            if (jwt.getPayload(JWTPayload.EXPIRES_AT) == null) {
                return null;
            }
            AccessTokenPayload payload = new AccessTokenPayload(Convert.toLong(jwt.getPayload(CLAIM_SHARE_ID)),
                    Convert.toStr(jwt.getPayload(CLAIM_SHARE_CODE)), Convert.toStr(jwt.getPayload(CLAIM_REPORT_CODE)),
                    Convert.toLong(jwt.getPayload(CLAIM_REPORT_ID)), Convert.toStr(jwt.getPayload(CLAIM_SEED)));
            if (ObjUtil.hasNull(payload.getShareId(), payload.getShareCode(), payload.getReportCode(),
                    payload.getReportId(), payload.getSeed())) {
                return null;
            }
            return payload;
        } catch (RuntimeException ex) { // 签名不符、格式错误、过期等一律视为无效
            return null;
        }
    }

    /**
     * @param seed token_seed 列里的随机令牌种子
     * @return 种子的 SHA-256 摘要前 {@value #SEED_DIGEST_LENGTH} 位（十六进制）
     */
    static String digestSeed(String seed) {
        return DigestUtil.sha256Hex(StrUtil.nullToEmpty(seed)).substring(0, SEED_DIGEST_LENGTH);
    }

    /**
     * 构建签名器（HS256）：配置了全局密钥时用它；否则用分享私有的 token_seed 派生
     *
     * 派生密钥 = SHA-256({@link AjReportProperties.Share#TOKEN_SIGNING_KEY_DOMAIN} + 原始种子)。种子是 32 字节安全随机数，只存在库里，
     * 不出现在响应、日志、令牌中；令牌里的 seed 是对原始种子单独做的 SHA-256 摘要，与这里的输入不同，不能用来推出签名密钥
     *
     * @param tokenSeed 分享的 token_seed
     * @return 签名器；未配置全局密钥且种子为空时返回 null
     */
    private JWTSigner buildJWTSigner(String tokenSeed) {
        // 情况一：配置了全局密钥，所有分享共用它签名（原有契约）
        String tokenSecret = properties.getShare().getTokenSecret();
        if (tokenSecret != null) {
            return JWTSignerUtil.hs256(tokenSecret.getBytes(StandardCharsets.UTF_8));
        }
        // 情况二：未配置全局密钥，用分享的种子派生；历史或异常记录的种子为空时无法签名
        if (StrUtil.isBlank(tokenSeed)) {
            return null;
        }
        return JWTSignerUtil.hs256(DigestUtil.sha256(AjReportProperties.Share.TOKEN_SIGNING_KEY_DOMAIN + tokenSeed));
    }

    // ========== 多租户 ==========

    @Override
    public Long getTenantIdByShareCode(String shareCode) {
        // 1. 匿名访问没有可信的租户：忽略租户，按编码查分享（仍排除已删除的）
        AjShareDO share = StrUtil.isEmpty(shareCode) ? null
                : TenantUtils.executeIgnore(() -> shareMapper.selectByCode(shareCode));

        // 2. 按分享记录的租户校验租户可用
        return validateShareTenant(share != null ? share.getTenantId() : null);
    }

    @Override
    public Long getTenantIdByAccessToken(String accessToken) {
        // 1. 按令牌里的 shareId 精确查出分享：shareId 还没认证，只用于定位；忽略租户，仍排除已删除的
        Long shareId = getUnverifiedShareId(accessToken);
        AjShareDO share = shareId == null ? null : TenantUtils.executeIgnore(() -> shareMapper.selectById(shareId));

        // 2. 用该分享的种子校验签名、算法、有效期：通过后才采用分享的租户
        if (share == null || parseAccessToken(accessToken, share.getTokenSeed()) == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }

        // 3. 按分享记录的租户校验租户可用；切换租户后，调用方仍须 validateAccess 完整校验
        return validateShareTenant(share.getTenantId());
    }

    /**
     * 校验分享所属的租户可用：不存在、禁用、过期，统一抛「链接已失效」
     */
    @VisibleForTesting
    Long validateShareTenant(Long tenantId) {
        if (tenantId == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        if (tenantFrameworkService != null) {
            try {
                tenantFrameworkService.validTenant(tenantId);
            } catch (RuntimeException ex) {
                throw exception(AJ_SHARE_LINK_INVALID);
            }
        }
        return tenantId;
    }

}
