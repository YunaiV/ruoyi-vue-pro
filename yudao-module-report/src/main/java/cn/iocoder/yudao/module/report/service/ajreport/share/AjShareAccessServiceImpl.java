package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSigner;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.web.AjServletUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 报表分享 Service 实现类（匿名访问端）
 *
 * 安全约定：
 * 1. 每次匿名请求都重新查库校验，任何一项不满足统一返回 {@code AJ_SHARE_LINK_INVALID}，不区分原因
 * 2. 分享码用常量时间比较；输错次数在 Redis 里按分享编码计数，超限后锁定
 * 3. 大屏取数的数据集必须是该报表已保存组件引用的数据集
 * 4. 取数按匿名处理：数据集的登录用户变量为空，不采用请求里碰巧带着的宿主登录身份，也不接受请求伪造的同名参数
 *
 * 访问令牌是 Hutool JWT（HS256），密钥为 {@code yudao.report.ajreport.share.token-secret}。载荷：
 * shareId、shareCode、reportCode、reportId（report_aj_report.id）、seed（分享记录 token_seed 列的 SHA-256 前
 * {@value #SEED_DIGEST_LENGTH} 位）、签发时间、过期时间。令牌只证明「通过了分享码校验」，每次请求仍须重新查库
 *
 * @author 芋道源码
 */
@Service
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
    private AjReportService reportService;
    @Resource
    private AjDashboardService dashboardService;

    @Resource
    private AjShareVerifyRedisDAO shareVerifyRedisDAO;

    @Resource
    private AjReportProperties properties;

    @Override
    public AjShareInfoRespVO getShareInfo(String shareCode) {
        AjShareDO share = getAvailableShare(shareCode);
        AjReportDO report = getAvailableReport(share);
        return new AjShareInfoRespVO(report.getType(), report.getName(),
                StrUtil.isNotEmpty(share.getPassword()));
    }

    @Override
    public AjShareVerifyRespVO verify(AjShareVerifyReqVO reqVO) {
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
                long failures = shareVerifyRedisDAO.increaseFailure(share.getCode(), maxFailures,
                        properties.getShare().getVerifyLockSeconds());
                throw exception(failures >= maxFailures ? AJ_SHARE_VERIFY_LOCKED : AJ_SHARE_VERIFY_FAILED);
            }
            shareVerifyRedisDAO.clearFailure(share.getCode());
        }

        // 3. 签发访问令牌：不晚于分享本身的过期时间
        long ttl = resolveTtlSeconds(share);
        if (ttl <= 0) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return new AjShareVerifyRespVO(createAccessToken(share, report.getId(), ttl), ttl);
    }

    @Override
    public AjShareDO validateAccess(String accessToken, String expectedReportType) {
        // 0. 标记为匿名分享访问：之后的取数不采用请求里碰巧带着的宿主登录身份，登录用户变量为空
        AjServletUtils.markShareRequest();

        // 1. 解析访问令牌
        AccessTokenPayload payload = parseAccessToken(accessToken);
        if (payload == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }

        // 2.1 校验分享仍可用，且与令牌一致
        AjShareDO share = shareMapper.selectById(payload.getShareId());
        if (!isShareAvailable(share)
                || ObjUtil.notEqual(share.getCode(), payload.getShareCode())
                || ObjUtil.notEqual(share.getReportCode(), payload.getReportCode())
                || !constantTimeEquals(digestSeed(share.getTokenSeed()), payload.getSeed())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        // 2.2 校验报表仍可用（类型等于分享创建时的类型），且与令牌、期望类型一致
        AjReportDO report = getAvailableReport(share);
        if (ObjUtil.notEqual(report.getId(), payload.getReportId())
                || ObjUtil.notEqual(report.getType(), expectedReportType)) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return share;
    }

    @Override
    public AjDashboardObjectVO getDashboard(String accessToken) {
        AjShareDO share = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        return dashboardService.getDashboard(share.getReportCode());
    }

    @Override
    public List<Map<String, Object>> getDashboardData(String accessToken, AjDashboardChartReqVO reqVO) {
        // 1.1 校验访问令牌
        AjShareDO share = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        // 1.2 校验数据集：必须是该报表已保存组件引用的数据集
        Set<String> setCodes = dashboardService.getReferencedSetCodes(share.getReportCode());
        if (reqVO.getSetCode() == null || !setCodes.contains(reqVO.getSetCode())) {
            throw exception(AJ_SHARE_DATA_SET_NOT_ALLOWED);
        }

        // 2. 取数：时间轴补全的点数有上限
        return dashboardService.getChartDataListForShare(reqVO);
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
     * 报表删除后同编码、同类型重建的，可以重新验证访问（已签发的令牌仍按旧报表编号校验，见 {@link #validateAccess}）；
     * 类型不同的，原链接打不开新内容，需要重新创建分享
     */
    private AjReportDO getAvailableReport(AjShareDO share) {
        AjReportDO report = reportService.getReportByCode(share.getReportCode());
        if (report == null || !CommonStatusEnum.isEnable(report.getStatus())
                || StrUtil.isEmpty(share.getReportType()) || ObjUtil.notEqual(report.getType(), share.getReportType())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return report;
    }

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
        Date now = new Date();
        return JWT.create()
                .setPayload(CLAIM_SHARE_ID, share.getId())
                .setPayload(CLAIM_SHARE_CODE, share.getCode())
                .setPayload(CLAIM_REPORT_CODE, share.getReportCode())
                .setPayload(CLAIM_REPORT_ID, reportId)
                .setPayload(CLAIM_SEED, digestSeed(share.getTokenSeed()))
                .setIssuedAt(now)
                .setExpiresAt(new Date(now.getTime() + ttlSeconds * 1000))
                .setSigner(newSigner())
                .sign();
    }

    /**
     * 校验签名、算法和有效期，并解析载荷
     *
     * @param token 访问令牌
     * @return 载荷；令牌为空、被篡改、算法不符、已过期、载荷不全时返回 null
     */
    private AccessTokenPayload parseAccessToken(String token) {
        if (StrUtil.isBlank(token)) {
            return null;
        }
        try {
            JWTSigner signer = newSigner();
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

    private JWTSigner newSigner() {
        return JWTSignerUtil.hs256(properties.getShare().getTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

}
