package cn.iocoder.yudao.module.report.framework.ajreport.core.http;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.HttpRequestRetryStrategy;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultRedirectStrategy;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder;
import org.apache.hc.client5.http.ssl.TrustAllStrategy;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.ssl.SSLContexts;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

import javax.net.ssl.SSLException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ-Report 的 HTTP 请求：HTTP 数据源、HTTP 数据集、Elasticsearch SQL，移植自 AJ-Report 的 DataSourceServiceImpl、
 * HttpClientConfig（RestTemplate + HttpClient 4 连接池），行为对齐如下（配置项 yudao.report.ajreport.http）：
 *
 * 1. 连接超时 2 秒、读取超时 30 秒、连接池获取 200 毫秒；连接池总数 1000、单路由 200；长连接默认保持 60 秒
 * 2. 重试 2 次，同 HttpClient 4 的 DefaultHttpRequestRetryHandler(2, true)：IO 异常重试（含已发送的 POST），
 *    超时、连接被拒、域名解析失败、SSL 异常不重试；不按状态码重试
 * 3. 重定向同 HttpClient 4 的 DefaultRedirectStrategy：GET、HEAD 跟随 301、302、307、308，303 一律改为 GET（HEAD 仍为 HEAD）跟随；
 *    其他方法的 3xx 不跟随，按普通响应返回（RestTemplate 只把 4xx、5xx 当错误）
 * 4. 信任所有 HTTPS 证书、不校验主机名；默认请求头 User-Agent、Accept-Encoding、Accept-Language、Connection，
 *    以及 RestTemplate 按响应类型加的 Accept；调用方传了同名请求头时以调用方为准
 * 5. 请求体只随 POST、PUT、PATCH 发送（RestTemplate + HttpClient 4 的其他方法不带请求体）；
 *    没有 Content-Type（或为空白）时同 StringHttpMessageConverter 用 text/plain;charset=UTF-8；
 *    请求头的值为 null 时按空串发送，名称为空的请求头不发送
 * 6. 地址同 RestTemplate 对字符串地址的处理：非法字符（空格、中文等）按 UTF-8 编码；已编码的 %XX 保持不变
 *
 * 与源的差异：不保存 Cookie（源的 HttpClient 全局共享 Cookie，会串到其他用户的请求）；不使用系统代理（源同样不用）；
 * 可选的响应体上限 max-response-bytes，默认 0 不限制（同源） TODO @AI：需要保持和源的差异么？
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjHttpExecutor {

    /**
     * 允许的请求方式，同 AJ-Report 用的 Spring HttpMethod.valueOf
     */
    public static final Set<String> ALLOWED_METHODS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE")));
    /**
     * 带请求体的请求方式
     */
    private static final Set<String> BODY_METHODS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "POST", "PUT", "PATCH")));

    /**
     * 默认请求头，同 AJ-Report 的 HttpClientConfig#getDefaultHeaders
     */
    static final String DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 6.1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/31.0.1650.16 Safari/537.36";
    private static final String[][] DEFAULT_HEADERS = {
            {HttpHeaders.USER_AGENT, DEFAULT_USER_AGENT},
            {HttpHeaders.ACCEPT_ENCODING, "gzip,deflate"},
            {HttpHeaders.ACCEPT_LANGUAGE, "zh-CN"},
            {HttpHeaders.CONNECTION, "Keep-Alive"},
            // RestTemplate 以 Object 接收响应时，按能读 Object 的消息转换器（Jackson）加的 Accept
            {HttpHeaders.ACCEPT, "application/json, application/*+json"}
    };
    private static final ContentType DEFAULT_CONTENT_TYPE = ContentType.create("text/plain", StandardCharsets.UTF_8);
    private static final int MAX_ERROR_LENGTH = 300;

    private final AjReportProperties properties;
    private final PoolingHttpClientConnectionManager connectionManager;
    private final CloseableHttpClient client;

    // TODO @AI：方法内注释？
    @SuppressWarnings("deprecation") // SSLConnectionSocketFactoryBuilder 在 httpclient5 5.4 起标记过时，用它兼容 5.2、5.3
    public AjHttpExecutor(AjReportProperties properties) {
        this.properties = properties;
        AjReportProperties.Http http = properties.getHttp();
        Timeout connectTimeout = Timeout.ofMilliseconds(http.getConnectTimeoutMs());
        Timeout readTimeout = Timeout.ofMilliseconds(http.getReadTimeoutMs());
        PoolingHttpClientConnectionManagerBuilder connectionManagerBuilder = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(http.getMaxTotalConnect()).setMaxConnPerRoute(http.getMaxConnectPerRoute())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(connectTimeout).setSocketTimeout(readTimeout).build());
        if (http.isTrustAllSsl()) {
            try {
                connectionManagerBuilder.setSSLSocketFactory(SSLConnectionSocketFactoryBuilder.create()
                        .setSslContext(SSLContexts.custom().loadTrustMaterial(TrustAllStrategy.INSTANCE).build())
                        .setHostnameVerifier(NoopHostnameVerifier.INSTANCE).build());
            } catch (GeneralSecurityException ex) {
                throw new IllegalStateException("初始化信任所有证书的 SSL 上下文失败", ex);
            }
        }
        this.connectionManager = connectionManagerBuilder.build();
        // 不调用 useSystemProperties：不使用系统代理
        this.client = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setRetryStrategy(new AjRetryStrategy(http.getRetryTimes()))
                .setRedirectStrategy(new AjRedirectStrategy())
                .disableCookieManagement()
                .disableAuthCaching()
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(Timeout.ofMilliseconds(http.getConnectionRequestTimeoutMs()))
                        .setResponseTimeout(readTimeout)
                        .setConnectionKeepAlive(TimeValue.ofSeconds(http.getKeepAliveSeconds()))
                        .setRedirectsEnabled(true).setCircularRedirectsAllowed(false).setMaxRedirects(50)
                        .build())
                .build();
    }

    /**
     * 发出请求，返回响应体文本；4xx、5xx 按失败处理
     *
     * @param url     参数替换之后的地址
     * @param method  请求方式
     * @param headers 参数替换之后的请求头，可为 null
     * @param body    请求体，可为 null；只在 POST、PUT、PATCH 时发送
     * @return 响应体文本
     */
    // TODO @AI：方法内注释？
    public String execute(String url, String method, Map<String, String> headers, String body) {
        URI uri = parseUri(url);
        String upperMethod = StrUtil.nullToEmpty(method).trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_METHODS.contains(upperMethod)) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求方式只支持 " + String.join("、", ALLOWED_METHODS));
        }
        boolean withBody = BODY_METHODS.contains(upperMethod);
        HttpUriRequestBase request = new HttpUriRequestBase(upperMethod, uri);
        ContentType contentType = DEFAULT_CONTENT_TYPE;
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                // 名称为空的请求头不发送：不是合法的请求头，HttpClient 遇到 null 名称还会直接抛异常
                if (StrUtil.isBlank(entry.getKey())) {
                    continue;
                }
                String value = StrUtil.nullToEmpty(entry.getValue());
                if (withBody && HttpHeaders.CONTENT_TYPE.equalsIgnoreCase(entry.getKey())) {
                    // 空白的 Content-Type 同没有设置（Spring HttpHeaders#getContentType 对空值返回 null），用默认值
                    if (StrUtil.isNotBlank(value)) {
                        ContentType parsed;
                        try {
                            parsed = ContentType.parse(value);
                        } catch (RuntimeException ex) {
                            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求头 Content-Type 不合法");
                        }
                        if (parsed != null) {
                            contentType = parsed;
                        }
                    }
                    continue; // 由请求体携带，不重复设置
                }
                request.setHeader(entry.getKey(), value);
            }
        }
        for (String[] header : DEFAULT_HEADERS) {
            if (!request.containsHeader(header[0])) {
                request.setHeader(header[0], header[1]);
            }
        }
        if (withBody) {
            Charset charset = contentType.getCharset() != null ? contentType.getCharset() : StandardCharsets.UTF_8;
            request.setEntity(new ByteArrayEntity(StrUtil.nullToEmpty(body).getBytes(charset), contentType));
        }
        int maxBytes = properties.getHttp().getMaxResponseBytes();
        try {
            return client.execute(request, response -> {
                int status = response.getCode();
                String text = readLimited(response.getEntity(), maxBytes);
                if (status >= HttpStatus.SC_CLIENT_ERROR) {
                    throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED,
                            "HTTP " + status + " " + StrUtil.maxLength(text.replaceAll("\\s+", " "), MAX_ERROR_LENGTH));
                }
                return text;
            });
        } catch (IOException ex) {
            log.warn("[execute][HTTP 请求失败：{}]", ex.getMessage());
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED,
                    StrUtil.maxLength(StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()), MAX_ERROR_LENGTH));
        }
    }

    /**
     * 解析请求地址：只校验格式和主机，不限制协议、主机、端口
     */
    // TODO @AI：方法内注释？
    private static URI parseUri(String url) {
        if (StrUtil.isBlank(url)) {
            throw exception(AJ_PARAM_REQUIRED, "apiUrl");
        }
        URI uri;
        try {
            uri = new URI(encodeIllegalChars(url.trim()));
        } catch (URISyntaxException ex) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求地址格式不正确");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求地址缺少主机");
        }
        return uri;
    }

    /**
     * 地址里 URI 不允许的字符（空格、中文、引号等）按 UTF-8 百分号编码；合法的 %XX 保持不变，其他 % 编码为 %25。
     * 对齐 AJ-Report 的 RestTemplate：字符串地址里未编码的字符由它编码，参数替换进地址的值不需要调用方编码
     */
    // TODO @AI：方法内注释？
    static String encodeIllegalChars(String url) {
        StringBuilder builder = null;
        for (int i = 0; i < url.length(); i++) {
            char ch = url.charAt(i);
            boolean keep = isUriChar(ch) || (ch == '%' && i + 2 < url.length()
                    && isHex(url.charAt(i + 1)) && isHex(url.charAt(i + 2)));
            if (keep) {
                if (builder != null) {
                    builder.append(ch);
                }
                continue;
            }
            if (builder == null) {
                builder = new StringBuilder(url.length() + 16).append(url, 0, i);
            }
            int end = i + 1;
            if (Character.isHighSurrogate(ch) && end < url.length() && Character.isLowSurrogate(url.charAt(end))) {
                end++;
            }
            for (byte b : url.substring(i, end).getBytes(StandardCharsets.UTF_8)) {
                builder.append('%').append(Character.toUpperCase(Character.forDigit((b >> 4) & 0xF, 16)))
                        .append(Character.toUpperCase(Character.forDigit(b & 0xF, 16)));
            }
            i = end - 1;
        }
        return builder == null ? url : builder.toString();
    }

    /**
     * RFC 3986 的非保留字符与保留字符
     */
    private static boolean isUriChar(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                || "-._~:/?#[]@!$&'()*+,;=".indexOf(ch) >= 0;
    }

    // TODO @AI：hutool 简化？
    private static boolean isHex(char ch) {
        return Character.digit(ch, 16) >= 0;
    }

    // TODO @AI：方法内注释？方法注释；
    // TODO @AI：使用 hutool 简化？
    private static String readLimited(HttpEntity entity, int maxBytes) throws IOException {
        if (entity == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = entity.getContent()) {
            if (in == null) {
                return "";
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (maxBytes > 0 && out.size() + read > maxBytes) {
                    throw exception(AJ_HTTP_RESPONSE_TOO_LARGE, maxBytes);
                }
                out.write(buffer, 0, read);
            }
        }
        Charset charset = StandardCharsets.UTF_8;
        try {
            ContentType contentType = ContentType.parse(entity.getContentType());
            if (contentType != null && contentType.getCharset() != null) {
                charset = contentType.getCharset();
            }
        } catch (RuntimeException ignored) {
            // 响应的 Content-Type 不规范时按 UTF-8 解码
        }
        return new String(out.toByteArray(), charset);
    }

    @PreDestroy
    public void destroy() {
        try {
            client.close();
        } catch (IOException ex) {
            log.debug("[destroy][关闭 HTTP 客户端失败：{}]", ex.getMessage());
        }
        connectionManager.close();
    }

    /**
     * @return 请求方式是否被允许
     */
    public static boolean isAllowedMethod(String method) {
        return method != null && ALLOWED_METHODS.contains(method.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * @return 允许的请求方式，用于提示
     */
    public static List<String> allowedMethods() {
        return Collections.unmodifiableList(new ArrayList<>(ALLOWED_METHODS));
    }

    /**
     * 重试策略，同 HttpClient 4 的 DefaultHttpRequestRetryHandler(retryCount, requestSentRetryEnabled = true)
     */
    static class AjRetryStrategy implements HttpRequestRetryStrategy {

        private static final List<Class<? extends IOException>> NON_RETRIABLE = Arrays.asList(
                InterruptedIOException.class, UnknownHostException.class, ConnectException.class, SSLException.class);

        private final int retryTimes;

        AjRetryStrategy(int retryTimes) {
            this.retryTimes = retryTimes;
        }

        @Override
        public boolean retryRequest(HttpRequest request, IOException exception, int execCount, HttpContext context) {
            if (execCount > retryTimes) {
                return false;
            }
            for (Class<? extends IOException> clazz : NON_RETRIABLE) {
                if (clazz.isInstance(exception)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean retryRequest(HttpResponse response, int execCount, HttpContext context) {
            return false;
        }

        @Override
        public TimeValue getRetryInterval(HttpResponse response, int execCount, HttpContext context) {
            return TimeValue.ZERO_MILLISECONDS;
        }

    }

    /**
     * 重定向判断，同 HttpClient 4.5 的 DefaultRedirectStrategy#isRedirected；
     * 重定向后的请求方式由 HttpClient 5 处理：303 改为 GET（HEAD 不变），其他保持原方式
     */
    static class AjRedirectStrategy extends DefaultRedirectStrategy {

        @Override
        public boolean isRedirected(HttpRequest request, HttpResponse response, HttpContext context) {
            String method = request.getMethod();
            boolean redirectable = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
            switch (response.getCode()) {
                case HttpStatus.SC_MOVED_TEMPORARILY:
                    return redirectable && response.containsHeader(HttpHeaders.LOCATION);
                case HttpStatus.SC_MOVED_PERMANENTLY:
                case HttpStatus.SC_TEMPORARY_REDIRECT:
                case HttpStatus.SC_PERMANENT_REDIRECT:
                    return redirectable;
                case HttpStatus.SC_SEE_OTHER:
                    return true;
                default:
                    return false;
            }
        }

    }

}
