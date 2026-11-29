package cn.iocoder.yudao.module.report.framework.ajreport.config;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.HashMap;
import java.util.Map;

/**
 * AJ-Report 配置项
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = AjReportProperties.PREFIX)
@Validated
@Data
public class AjReportProperties {

    /**
     * 配置前缀
     */
    public static final String PREFIX = "yudao.report.ajreport";

    /**
     * 分享访问令牌请求头的占位符，供匿名接口的 @RequestHeader 使用：取 {@link Share#getTokenHeader()} 的配置，缺省为默认请求头
     */
    public static final String SHARE_TOKEN_HEADER_PLACEHOLDER = "${" + PREFIX + ".share.token-header:" + Share.DEFAULT_TOKEN_HEADER + "}";

    /**
     * SQL 限制
     */
    @Valid
    private Sql sql = new Sql();
    /**
     * HTTP 请求
     */
    @Valid
    private Http http = new Http();
    /**
     * 分享
     */
    @Valid
    private Share share = new Share();
    /**
     * Excel 报表：只有可选的字体路径，没有需要启动时校验的取值
     */
    private Excel excel = new Excel();
    /**
     * 数据集结果缓存
     */
    @Valid
    private Cache cache = new Cache();

    /**
     * 数据集结果缓存（AF.07）：每个数据集的缓存时长由数据集的 cacheTime 配置，默认 0 不缓存；这里是全局上限与容量。
     * 当前节点内存缓存，生效范围见 AjDataSetResultCache
     */
    @Data
    public static class Cache {

        /**
         * 缓存时长上限，单位：秒；数据集配置的时长超过它时按它生效；0 表示全局关闭结果缓存
         */
        @Min(value = 0, message = PREFIX + ".cache.max-ttl-seconds 不能小于 0（0 表示关闭结果缓存）")
        private int maxTtlSeconds = 3600;
        /**
         * 所有缓存结果的总行数上限，超过时淘汰最久未用的
         */
        @Min(value = 1, message = PREFIX + ".cache.max-total-rows 不能小于 1")
        private int maxTotalRows = 100000;
        /**
         * 单次结果的行数上限，超过时不缓存
         */
        @Min(value = 1, message = PREFIX + ".cache.max-entry-rows 不能小于 1")
        private int maxEntryRows = 5000;

    }

    /**
     * SQL 查询配置，默认值同 AJ-Report：不限行数、不设超时、不设只读
     */
    @Data
    public static class Sql {

        /**
         * 单次查询最多行数，超过时报错；0 表示不限制（同 AJ-Report）
         */
        @Min(value = 0, message = PREFIX + ".sql.max-rows 不能小于 0（0 表示不限制）")
        private int maxRows = 0;
        /**
         * 单条语句超时，单位：秒；0 表示不设置（同 AJ-Report）
         */
        @Min(value = 0, message = PREFIX + ".sql.query-timeout-seconds 不能小于 0（0 表示不设置）")
        private int queryTimeoutSeconds = 0;
        /**
         * 是否以只读连接执行查询（只读、关闭自动提交、结束后回滚）；默认 false（同 AJ-Report）
         */
        private boolean readOnly = false;

    }

    /**
     * HTTP 请求配置，默认值同 AJ-Report 的 spring.http-client.pool（HttpClientPoolConfig）
     */
    @Data
    public static class Http {

        /**
         * 连接超时，单位：毫秒
         */
        @Min(value = 0, message = PREFIX + ".http.connect-timeout-ms 不能小于 0")
        private int connectTimeoutMs = 2000;
        /**
         * 读取超时，单位：毫秒
         */
        @Min(value = 0, message = PREFIX + ".http.read-timeout-ms 不能小于 0")
        private int readTimeoutMs = 30000;
        /**
         * 从连接池获取连接的超时，单位：毫秒
         */
        @Min(value = 0, message = PREFIX + ".http.connection-request-timeout-ms 不能小于 0")
        private int connectionRequestTimeoutMs = 200;
        /**
         * 失败重试次数：连接重置等 IO 异常时重试，超时、连接被拒、域名解析失败、SSL 异常不重试
         */
        @Min(value = 0, message = PREFIX + ".http.retry-times 不能小于 0")
        private int retryTimes = 2;
        /**
         * 连接池最大连接数
         */
        @Min(value = 1, message = PREFIX + ".http.max-total-connect 不能小于 1")
        private int maxTotalConnect = 1000;
        /**
         * 连接池单个路由的最大连接数
         */
        @Min(value = 1, message = PREFIX + ".http.max-connect-per-route 不能小于 1")
        private int maxConnectPerRoute = 200;
        /**
         * 长连接保持时间，单位：秒；响应头 Keep-Alive 带 timeout 时以响应头为准，其次是 {@link #keepAliveTargetHost}
         */
        private int keepAliveSeconds = 60;
        /**
         * 按目标主机覆盖长连接保持时间，key 为主机名（不区分大小写），value 单位：秒；
         * 优先级同 AJ-Report：响应头 Keep-Alive 的 timeout > 这里的主机配置 > {@link #keepAliveSeconds}。
         * 主机名带点时 properties 写法为 keep-alive-target-host[api.example.com]=5
         */
        private Map<String, Integer> keepAliveTargetHost = new HashMap<>();
        /**
         * 是否信任所有 HTTPS 证书并跳过主机名校验，同 AJ-Report
         */
        private boolean trustAllSsl = true;
        /**
         * 响应体上限，单位：字节；0 表示不限制（同 AJ-Report）
         */
        @Min(value = 0, message = PREFIX + ".http.max-response-bytes 不能小于 0（0 表示不限制）")
        private int maxResponseBytes = 0;

    }

    @Data
    public static class Share {

        /**
         * 携带访问令牌的默认请求头，与前端 share/access.ts 一致
         */
        public static final String DEFAULT_TOKEN_HEADER = "Aj-Share-Token";
        /**
         * 分享令牌密钥的最小长度
         */
        public static final int TOKEN_SECRET_MIN_LENGTH = 32;
        /**
         * 未配置 {@link #tokenSecret} 时，派生签名密钥的固定用途前缀：与载荷里的种子摘要（只对种子做 SHA-256）区分开
         *
         * 派生密钥 = SHA-256(本前缀 + 原始 token_seed)。前缀不是密钥，保密性来自每条分享私有的 32 字节随机种子
         */
        public static final String TOKEN_SIGNING_KEY_DOMAIN = "yudao:ajreport:share-access-token:hs256:";

        /**
         * 分享访问令牌的签名密钥，可选；配置时长度 ≥ 32
         *
         * 不配置时，每条分享用自己私有的随机 token_seed 派生签名密钥，同一个库的各节点、重启前后一致，无需额外配置。
         * 配置后所有分享共用它签名；访问令牌用 HS256 签名，密钥太短可以离线暴力破解后伪造任意分享的令牌，
         * 32 个字符对应 HS256 建议的 256 位密钥长度
         */
        private String tokenSecret;
        /**
         * 携带访问令牌的请求头；改动时前端 share/access.ts 要一起改
         */
        @NotBlank(message = PREFIX + ".share.token-header 不能为空")
        private String tokenHeader = DEFAULT_TOKEN_HEADER;
        /**
         * 匿名访问令牌有效期，单位：秒
         */
        @Min(value = 1, message = PREFIX + ".share.access-token-ttl-seconds 不能小于 1")
        private int accessTokenTtlSeconds = 900;
        /**
         * 分享码最多输错次数
         */
        @Min(value = 1, message = PREFIX + ".share.verify-max-failures 不能小于 1")
        private int verifyMaxFailures = 5;
        /**
         * 输错超限后的锁定时间，单位：秒
         */
        @Min(value = 1, message = PREFIX + ".share.verify-lock-seconds 不能小于 1")
        private int verifyLockSeconds = 600;

        /**
         * 校验分享令牌密钥：未配置时合法；配置时不能为空白（Hutool 判空，全角空格、NBSP 等也算空白），长度不小于 {@link #TOKEN_SECRET_MIN_LENGTH}
         *
         * @return 是否合法
         */
        @AssertTrue(message = "AJ 报表的 " + PREFIX + ".share.token-secret（分享访问令牌的签名密钥）配置时，长度不小于 "
                + TOKEN_SECRET_MIN_LENGTH + "；不需要时整项删除")
        public boolean isTokenSecretValid() {
            return tokenSecret == null
                    || (StrUtil.isNotBlank(tokenSecret) && tokenSecret.length() >= TOKEN_SECRET_MIN_LENGTH);
        }

    }

    @Data
    public static class Excel {

        /**
         * PDF 导出用的中文字体文件
         */
        private String pdfFontPath;

    }

}
