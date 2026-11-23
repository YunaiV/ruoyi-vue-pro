package cn.iocoder.yudao.module.report.framework.ajreport.core.share;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSigner;
import cn.hutool.jwt.signers.JWTSignerUtil;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;

// TODO @AI：hutool utils 可以简化里面一些逻辑么？
// TODO @AI：这个放在这里，会不会有点怪？是不是应该放到 share service 那？搞个接口？搞个调用？
/**
 * AJ 分享访问令牌的签发与校验
 *
 * 令牌是 Hutool JWT（HS256），密钥为 {@code yudao.report.ajreport.share.token-secret}。载荷：
 * shareId、shareCode、reportCode、reportId（report_aj_report.id）、seed（分享记录 token_seed 列的 SHA-256 前
 * {@value #SEED_DIGEST_LENGTH} 位）、签发时间、过期时间。令牌只证明「通过了分享码校验」，每次请求仍须重新查库，
 * 见 AjShareAccessService
 *
 * @author 芋道源码
 */
@Component
public class AjShareTokenService {

    /**
     * 种子摘要的长度（十六进制字符数）
     */
    public static final int SEED_DIGEST_LENGTH = 32;

    private static final String CLAIM_SHARE_ID = "shareId";
    private static final String CLAIM_SHARE_CODE = "shareCode";
    private static final String CLAIM_REPORT_CODE = "reportCode";
    private static final String CLAIM_REPORT_ID = "reportId";
    private static final String CLAIM_SEED = "seed";

    @Resource
    private AjReportProperties properties;

    /**
     * 令牌载荷
     */
    // TODO @AI：注释下变量；
    @Data
    @AllArgsConstructor
    public static class Payload {

        private Long shareId;
        private String shareCode;
        private String reportCode;
        private Long reportId;
        /**
         * 种子摘要
         */
        private String seed;

    }

    /**
     * @param share 分享记录
     * @return 访问令牌的有效秒数：配置的令牌有效期与分享剩余有效期的较小值；分享已过期时 ≤ 0
     */
    // TODO @AI：方法注释；
    public long resolveTtlSeconds(AjShareDO share) {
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
     */
    public String createAccessToken(AjShareDO share, Long reportId, long ttlSeconds) {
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
     * @return 载荷；令牌为空、被篡改、算法不符、已过期、载荷不全时返回 null
     */
    public Payload parseAccessToken(String token) {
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
            Payload payload = new Payload(Convert.toLong(jwt.getPayload(CLAIM_SHARE_ID)),
                    Convert.toStr(jwt.getPayload(CLAIM_SHARE_CODE)), Convert.toStr(jwt.getPayload(CLAIM_REPORT_CODE)),
                    Convert.toLong(jwt.getPayload(CLAIM_REPORT_ID)), Convert.toStr(jwt.getPayload(CLAIM_SEED)));
            if (payload.shareId == null || payload.shareCode == null || payload.reportCode == null
                    || payload.reportId == null || payload.seed == null) {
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
    public static String digestSeed(String seed) {
        return DigestUtil.sha256Hex(StrUtil.nullToEmpty(seed)).substring(0, SEED_DIGEST_LENGTH);
    }

    private JWTSigner newSigner() {
        return JWTSignerUtil.hs256(properties.getShare().getTokenSecret().getBytes(StandardCharsets.UTF_8));
    }

}
