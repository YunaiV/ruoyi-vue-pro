package cn.iocoder.yudao.module.report.framework.ajreport.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AJ-Report 配置项
 *
 * @author 芋道源码
 */
@ConfigurationProperties(prefix = AjReportProperties.PREFIX)
@Data
public class AjReportProperties {

    public static final String PREFIX = "yudao.report.ajreport";

    // TODO @芋艿：多租户的考虑；
    /**
     * 允许使用 AJ-Report 的租户编号
     *
     * 宿主开启多租户时必填：只有这个租户的请求能访问 /report/aj/**；匿名分享请求按它执行
     */
    private Long allowedTenantId;

    /**
     * SQL 限制
     */
    private Sql sql = new Sql();
    /**
     * HTTP 请求
     */
    private Http http = new Http();
    /**
     * 分享
     */
    private Share share = new Share();
    /**
     * Excel 报表
     */
    private Excel excel = new Excel();

    /**
     * SQL 查询配置，默认值同 AJ-Report：不限行数、不设超时、不设只读
     */
    @Data
    public static class Sql {

        /**
         * 单次查询最多行数，超过时报错；0 表示不限制（同 AJ-Report）
         */
        private int maxRows = 0;
        /**
         * 单条语句超时，单位：秒；0 表示不设置（同 AJ-Report）
         */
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
        private int connectTimeoutMs = 2000;
        /**
         * 读取超时，单位：毫秒
         */
        private int readTimeoutMs = 30000;
        /**
         * 从连接池获取连接的超时，单位：毫秒
         */
        private int connectionRequestTimeoutMs = 200;
        /**
         * 失败重试次数：连接重置等 IO 异常时重试，超时、连接被拒、域名解析失败、SSL 异常不重试
         */
        private int retryTimes = 2;
        /**
         * 连接池最大连接数
         */
        private int maxTotalConnect = 1000;
        /**
         * 连接池单个路由的最大连接数
         */
        private int maxConnectPerRoute = 200;
        /**
         * 长连接保持时间，单位：秒；响应头 Keep-Alive 带 timeout 时以响应头为准
         */
        private int keepAliveSeconds = 60;
        /**
         * 是否信任所有 HTTPS 证书并跳过主机名校验，同 AJ-Report
         */
        private boolean trustAllSsl = true;
        /**
         * 响应体上限，单位：字节；0 表示不限制（同 AJ-Report）
         */
        private int maxResponseBytes = 0;

    }

    @Data
    public static class Share {

        /**
         * 分享访问令牌的签名密钥，必填，长度 ≥ 32
         */
        private String tokenSecret;
        /**
         * 匿名访问令牌有效期，单位：秒
         */
        private int accessTokenTtlSeconds = 900;
        /**
         * 分享码最多输错次数
         */
        private int verifyMaxFailures = 5;
        /**
         * 输错超限后的锁定时间，单位：秒
         */
        private int verifyLockSeconds = 600;

    }

    @Data
    public static class Excel {

        /**
         * PDF 导出用的中文字体文件
         */
        private String pdfFontPath;

    }

}
