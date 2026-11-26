package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.CharUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.ConnectionKeepAliveStrategy;
import org.apache.hc.client5.http.HttpRequestRetryStrategy;
import org.apache.hc.client5.http.RouteInfo;
import org.apache.hc.client5.http.classic.ExecChain;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultRedirectStrategy;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder;
import org.apache.hc.client5.http.ssl.TrustAllStrategy;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HeaderElement;
import org.apache.hc.core5.http.HeaderElements;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.message.MessageSupport;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.ssl.SSLContexts;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.util.PropertyPlaceholderHelper;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import javax.net.ssl.SSLException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.*;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_API_URL;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_BODY;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_HEADER;
import static cn.iocoder.yudao.module.report.dal.dataobject.ajreport.datasource.AjDataSourceDO.CONFIG_KEY_METHOD;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceExecutor.requireKey;

/**
 * AJ-Report 的 HTTP 请求：HTTP 数据源、HTTP 数据集、Elasticsearch SQL，移植自 AJ-Report 的 DataSourceServiceImpl（含取数的参数替换、
 * 结果解析，见 {@link #query(Long, AjDataSourceTypeEnum, JSONObject, AjDataSourceQuery)}）、
 * HttpClientConfig（RestTemplate + HttpClient 4 连接池）。同源用 Spring RestTemplate 发请求、按响应 Content-Type 转换响应体，
 * 底层是本类自己的 HttpClient 5 连接池，行为对齐如下（配置项 yudao.report.ajreport.http）：
 *
 * 1. 连接超时 2 秒、读取超时 30 秒、连接池获取 200 毫秒；连接池总数 1000、单路由 200；长连接保持时间同源：
 *    响应头 Keep-Alive 的 timeout > 按目标主机配置的 keep-alive-target-host > 默认 60 秒
 * 2. 重试 2 次，同 HttpClient 4 的 DefaultHttpRequestRetryHandler(2, true)：IO 异常重试（含已发送的 POST），
 *    超时、连接被拒、域名解析失败、SSL 异常不重试；不按状态码重试
 * 3. 重定向同 HttpClient 4 的 DefaultRedirectStrategy：GET、HEAD 跟随 301、302、307、308，303 一律改为 GET（HEAD 仍为 HEAD）跟随；
 *    其他方法的 3xx 不跟随，按普通响应返回（RestTemplate 只把 4xx、5xx 当错误）
 * 4. 信任所有 HTTPS 证书、不校验主机名；默认请求头 User-Agent、Accept-Encoding、Accept-Language、Connection，
 *    以及 RestTemplate 按响应类型加的 Accept；调用方传了同名请求头时以调用方为准
 * 5. 请求体只随 POST、PUT、PATCH 发送；没有 Content-Type（或为空白）时同 StringHttpMessageConverter 用 text/plain;charset=UTF-8；
 *    请求头的值为 null 时按空串发送，名称为空的请求头不发送
 * 6. 地址同 RestTemplate 对字符串地址的处理：非法字符（空格、中文等）按 UTF-8 编码；已编码的 %XX 保持不变
 * 7. 响应体同 RestTemplate.exchange(..., Object.class)：只有 Jackson 能读 Object，按响应 Content-Type 转换：
 *    application/json、application/*+json 转成 Map、List、String、数字等，空响应体为 null；
 *    其他类型（text/plain 即使内容是 JSON、没有 Content-Type 但有内容）、JSON 不合法、4xx、5xx 都按连接失败报错
 *
 * 与源的差异：
 * 1. 不保存 Cookie（源的 HttpClient 全局共享 Cookie）；不使用系统代理，同源
 *    为什么不对齐？共享 Cookie 会把一个请求收到的 Cookie 带到其他用户的请求
 * 2. 可选的响应体上限 max-response-bytes，默认 0 不限制（同源），只在部署方配置后生效；
 *    配置后先把完整的最终响应体（解压之后）读进不超过上限的缓存，再交给 RestTemplate 转换
 *    为什么不对齐？默认同源，只是给部署方的可选资源保护
 * 3. 源的 DELETE 也带请求体、GET 也带 Content-Type 请求头（Spring 5 + HttpClient 4 的行为），这里按已确认的行为不带
 * 4. 源的 RestTemplate 还有 CBOR 转换器（Accept 多一个 application/cbor，能读 CBOR 响应），宿主没有 jackson-dataformat-cbor，
 *    暂不引入，是否对齐待确认
 * 5. 错误信息不带请求地址：IO 异常只取异常本身的信息；4xx、5xx 按 Spring 5 的格式「状态码 状态描述: "响应体"」；
 *    压缩空白并限长 {@link #MAX_ERROR_LENGTH}（源原样带上异常信息、响应体）
 *    为什么不对齐？地址里可能有令牌；4xx、5xx 的响应体可能是整页 HTML，原样放进提示没法看。JDBC、脚本的错误信息同样限长
 *
 * @author 芋道源码
 */
@Slf4j
@Component
public class AjHttpExecutor implements AjDataSourceExecutor {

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
            {HttpHeaders.CONNECTION, "Keep-Alive"}
    };
    /**
     * 错误提示里响应内容、异常信息的最大长度
     */
    private static final int MAX_ERROR_LENGTH = 300;
    /**
     * 动态参数占位符 ${参数名}：保存时还没有参数值，校验请求头 JSON 前先替换成固定文本
     */
    private static final Pattern CONFIG_PLACEHOLDER = Pattern.compile("\\$\\{[^}]*}");
    /**
     * 参数占位符，同 AJ-Report 的 ParamsResolverHelper
     */
    private static final String PLACEHOLDER_PREFIX = "${";
    /**
     * 参数占位符解析器：${参数名}
     */
    private static final PropertyPlaceholderHelper PLACEHOLDER_HELPER = new PropertyPlaceholderHelper(PLACEHOLDER_PREFIX, "}");

    /**
     * AJ 报表配置，取超时、响应体上限等
     */
    private final AjReportProperties properties;
    /**
     * 连接池，销毁时关闭
     */
    private final PoolingHttpClientConnectionManager connectionManager;
    /**
     * HTTP 客户端
     */
    private final CloseableHttpClient client;
    /**
     * 发请求、转换响应体，底层是 {@link #client}
     */
    private final RestTemplate restTemplate;

    @SuppressWarnings("deprecation") // SSLConnectionSocketFactoryBuilder 在 httpclient5 5.4 起标记过时，用它兼容 5.2、5.3
    public AjHttpExecutor(AjReportProperties properties) {
        this.properties = properties;
        // 1.1 连接池：总数、单路由上限，连接超时、读取超时
        AjReportProperties.Http http = properties.getHttp();
        Timeout connectTimeout = Timeout.ofMilliseconds(http.getConnectTimeoutMs());
        Timeout readTimeout = Timeout.ofMilliseconds(http.getReadTimeoutMs());
        PoolingHttpClientConnectionManagerBuilder connectionManagerBuilder = PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(http.getMaxTotalConnect()).setMaxConnPerRoute(http.getMaxConnectPerRoute())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(connectTimeout).setSocketTimeout(readTimeout).build());
        // 1.2 同源：信任所有 HTTPS 证书、不校验主机名（trust-all-ssl 默认开启，可关闭）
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
        // 2. 客户端：重试、重定向、长连接保持时间同 HttpClient 4；不存 Cookie、不缓存认证；不调用 useSystemProperties，不使用系统代理；
        //    最外层限制响应体大小（重定向、解压之后的最终响应体）
        this.client = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setRetryStrategy(new AjRetryStrategy(http.getRetryTimes()))
                .setRedirectStrategy(new AjRedirectStrategy())
                .disableCookieManagement()
                .disableAuthCaching()
                .addExecInterceptorFirst("aj-max-response-bytes", this::limitResponse)
                .setKeepAliveStrategy(new AjKeepAliveStrategy(http))
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(Timeout.ofMilliseconds(http.getConnectionRequestTimeoutMs()))
                        .setResponseTimeout(readTimeout)
                        .setRedirectsEnabled(true).setCircularRedirectsAllowed(false).setMaxRedirects(50)
                        .build())
                .build();
        // 3. RestTemplate：同源 HttpClientConfig#createRestTemplate 的消息转换器里与本类有关的两个，顺序同源。
        //    请求体是字符串，由 UTF-8 的 StringHttpMessageConverter 写；响应体按 Object 读，源的转换器里只有 Jackson 能读。
        //    不用宿主 RestTemplate 的默认转换器：它还带 YAML 等转换器，会多读 application/yaml 等响应。
        //    超时、连接池都由 client 提供，工厂不再设置；错误处理同源用默认的 DefaultResponseErrorHandler
        this.restTemplate = new RestTemplate(Arrays.asList(
                new StringHttpMessageConverter(StandardCharsets.UTF_8), new MappingJackson2HttpMessageConverter()));
        this.restTemplate.setRequestFactory(new HttpComponentsClientHttpRequestFactory(client));
    }

    @Override
    public AjDataSourceTypeEnum.Family getFamily() {
        return AjDataSourceTypeEnum.Family.HTTP;
    }

    /**
     * 校验连接配置（HTTP、Elasticsearch SQL）：四个键都要有，请求方式受限，请求头必须是 JSON 对象
     */
    @Override
    public void validateConfig(AjDataSourceTypeEnum type, JSONObject config) {
        // 1. 四个键都要有
        requireKey(config, CONFIG_KEY_API_URL);
        requireKey(config, CONFIG_KEY_METHOD);
        if (!config.containsKey(CONFIG_KEY_HEADER)) {
            throw exception(AJ_PARAM_REQUIRED, CONFIG_KEY_HEADER);
        }
        if (!config.containsKey(CONFIG_KEY_BODY)) {
            throw exception(AJ_PARAM_REQUIRED, CONFIG_KEY_BODY);
        }
        // 2. 请求方式
        if (!isAllowedMethod(config.getString(CONFIG_KEY_METHOD))) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求方式只支持 " + String.join("、", allowedMethods()));
        }
        // 3. 请求头必须是 JSON 对象：可以有 ${参数} 占位符，取数时才替换；保存时先替换成固定文本再解析
        parseConfigHeaders(CONFIG_PLACEHOLDER.matcher(StrUtil.nullToEmpty(config.getString(CONFIG_KEY_HEADER))).replaceAll("0"));
    }

    /**
     * 测试连接：按配置发一次请求，不替换参数、不解析响应
     */
    @Override
    public void testConnection(AjDataSourceTypeEnum type, JSONObject config) {
        String url = config.getString(CONFIG_KEY_API_URL);
        String method = config.getString(CONFIG_KEY_METHOD);
        Map<String, String> headers = parseConfigHeaders(config.getString(CONFIG_KEY_HEADER));
        String body = config.getString(CONFIG_KEY_BODY);
        // HTTP 的请求头 Accept 允许文本时，同数据集取数按文本接收响应体（只测连接，不解析）
        if (type == AjDataSourceTypeEnum.HTTP && acceptsText(headers)) {
            execute(url, method, headers, body, String.class);
            return;
        }
        execute(url, method, headers, body);
    }

    /**
     * 解析保存、测试连接时提交的请求头：JSON 对象，值转成字符串；空串表示没有请求头。
     * 用宿主 JsonUtils（Jackson）解析，嵌套对象、数组、非 JSON 对象都抛出解析异常；取数时同源用 fastjson 解析，见 {@link #parseHeaders}
     */
    static Map<String, String> parseConfigHeaders(String header) {
        if (StrUtil.isBlank(header)) {
            return Collections.emptyMap();
        }
        Map<String, String> headers = JsonUtils.parseObject(header, new TypeReference<Map<String, String>>() {});
        return headers != null ? headers : Collections.emptyMap();
    }

    // ========== 取数 ==========

    /**
     * 同源 executeHttp、executeElasticsearchSql（analysisHttpConfig）：
     * 请求地址、请求头文本里的 ${参数} 先用查询参数替换，再把请求头解析成 JSON；请求体是替换后的 query，由 {@link #execute} 发出
     *
     * @param dataSourceId 不使用：HTTP 数据集没有数据源
     * @param type         数据源类型：http（含 HTTP 数据集）、elasticsearch_sql，用于分页判断和结果解析
     * @param config       请求配置：HTTP 类数据源的连接配置，或 HTTP 数据集的请求信息；取其中的地址、请求方式、请求头
     * @param query        取数请求：请求体为 query
     * @return 数据：分页时 Elasticsearch SQL 的 total 为 0
     */
    @Override
    public PageResult<JSONObject> query(Long dataSourceId, AjDataSourceTypeEnum type, JSONObject config, AjDataSourceQuery query) {
        AjHttpRequestConfig request = AjHttpRequestConfig.of(config);
        boolean elastic = type == AjDataSourceTypeEnum.ELASTIC_SEARCH_SQL;
        Map<String, Object> params = query.getParams();
        // 1. 分页：同源 total，Elasticsearch SQL 的 total 为 0；HTTP 类型不支持（源在 default 分支抛错）。不解析 pageNo、pageSize 的值
        PageResult<JSONObject> result = PageResult.empty();
        if (query.containsPage()) {
            if (!elastic) {
                throw exception(AJ_DATA_SET_PAGE_NOT_SUPPORTED, type.getType());
            }
            result.setTotal(0L);
        }
        // 2. 参数替换：请求体、请求地址、请求头；同源，请求头先替换文本，再解析 JSON
        String requestBody = resolveParams(params, query.getQuery());
        String url = resolveParams(params, StrUtil.trim(request.getApiUrl()));
        Map<String, String> headers = parseHeaders(resolveParams(params, request.getHeader()));
        // 3. 发出请求，解析结果：同源 Elasticsearch SQL 按 JSONObject 接收；HTTP 按 Object 接收，再转成 JSON 文本解析。
        //    请求头 Accept 允许文本时（如接口按 text/html、text/plain 返回 JSON），按文本接收响应体，须是完整的 JSON
        String method = request.getMethod();
        if (elastic) {
            result.setList(parseElasticsearchResult(execute(url, method, headers, requestBody, JSONObject.class)));
        } else if (acceptsText(headers)) {
            result.setList(parseHttpText(execute(url, method, headers, requestBody, String.class)));
        } else {
            result.setList(parseHttpResult(JSON.toJSONString(execute(url, method, headers, requestBody))));
        }
        return result;
    }

    /**
     * 参数替换（HTTP、Elasticsearch SQL 的请求使用；SQL 数据集改为绑定值，见 AjSqlTemplate），
     * 同 AJ-Report 的 DataSetParamServiceImpl#transform、ParamsResolverHelper#resolveParams：
     * 1. 空白文本原样返回；含 ${ 时用 Spring 的 PropertyPlaceholderHelper 替换，参数值按 {@code param.get(key) + ""} 取，
     *    不存在的参数替换成字符串 "null"；参数值里的占位符会继续解析
     * 2. 替换后仍含 ${（例如占位符没有闭合），报参数替换不完整
     *
     * 注意：与源一致，参数值不做任何转义、边界校验。匿名分享（{@code AjShareAccessController}，PermitAll）取数时
     * 访问者传入的查询参数会进入请求地址、请求头和请求体，Elasticsearch SQL 的语句同样可以被参数改变结构
     *
     * @param context     参数；可为 null（源为 null 时含占位符会空指针，这里按参数不存在处理）
     * @param query       待替换的文本
     * @return 替换后的文本
     */
    static String resolveParams(Map<String, Object> context, String query) {
        if (StrUtil.isBlank(query)) {
            return query;
        }
        if (query.contains(PLACEHOLDER_PREFIX)) {
            try {
                query = PLACEHOLDER_HELPER.replacePlaceholders(query,
                        key -> String.valueOf(context == null ? null : context.get(key)));
            } catch (IllegalArgumentException ex) { // 占位符循环引用
                throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
            }
        }
        if (query.contains(PLACEHOLDER_PREFIX)) {
            throw exception(AJ_DATA_SET_PARAM_INCOMPLETE);
        }
        return query;
    }

    /**
     * 解析取数时的请求头：JSON 对象，值转成字符串（null 为空串）；空白表示没有请求头
     */
    private static Map<String, String> parseHeaders(String header) {
        Map<String, String> headers = new HashMap<>();
        if (StrUtil.isBlank(header)) {
            return headers;
        }
        // 同源用 fastjson 解析：请求头里的 JSON 写法（如单引号）与源一致
        try {
            JSONObject json = JSON.parseObject(header);
            if (json != null) {
                json.forEach((key, value) -> headers.put(key, value == null ? "" : String.valueOf(value)));
            }
        } catch (com.alibaba.fastjson.JSONException | ClassCastException ex) {
            throw exception(AJ_DATA_SET_HTTP_CONFIG_INVALID, "请求头不是合法的 JSON 对象");
        }
        return headers;
    }

    /**
     * 按文本接收的响应体（请求头 Accept 允许文本时，见 {@link #acceptsText}）的解析：须是完整的 JSON，
     * 之后同 {@link #parseHttpResult}：对象一行、对象数组每个元素一行，字符串、数字、布尔、null 与空响应体是一个空对象。
     * 不是 JSON（如 text/html 的登录页）、被截断、后面还有多余内容的，按解析失败，不当作一个空对象
     *
     * @param text 响应体，可为 null
     * @return 数据行
     */
    static List<JSONObject> parseHttpText(String text) {
        String json = StrUtil.trim(text);
        if (StrUtil.isNotEmpty(json)) {
            try {
                JSON.parse(json);
            } catch (RuntimeException ex) {
                throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(ex.getMessage(), 200));
            }
        }
        return parseHttpResult(json);
    }

    /**
     * 同源 executeHttp 的结果解析：响应体（Object）先转成 JSON 文本，{} 开头结尾是单个对象；[] 开头结尾是对象数组；
     * 其他（空响应体为 null、字符串、数字、布尔）是一个空对象。数组元素不是对象时源抛出未处理的异常，这里按解析失败
     *
     * @param text 响应体转成的 JSON 文本，可为 null
     * @return 数据行
     */
    static List<JSONObject> parseHttpResult(String text) {
        String json = StrUtil.trimToEmpty(text);
        try {
            // 1.1 单个对象：作为一行
            if (json.startsWith("{") && json.endsWith("}")) {
                List<JSONObject> result = new ArrayList<>();
                result.add(JSON.parseObject(json));
                return result;
            }
            // 1.2 对象数组：每个元素一行
            if (json.startsWith("[") && json.endsWith("]")) {
                return JSON.parseArray(json, JSONObject.class);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(ex.getMessage(), 200));
        }
        // 2. 其他：一个空对象，同源
        List<JSONObject> result = new ArrayList<>();
        result.add(new JSONObject());
        return result;
    }

    /**
     * 同源 executeElasticsearchSql 的结果解析：columns 的 name 作键，rows 的每个值取字符串
     *
     * @param body 响应体，null（空响应体）时没有数据（源返回 null，这里统一为空列表）
     * @return 数据行
     */
    static List<JSONObject> parseElasticsearchResult(JSONObject body) {
        List<JSONObject> result = new ArrayList<>();
        if (body == null) {
            return result;
        }
        try {
            // 按列名把每行的值拼成对象，列顺序即字段顺序
            JSONArray columns = body.getJSONArray("columns");
            JSONArray rows = body.getJSONArray("rows");
            for (int i = 0; i < rows.size(); i++) {
                JSONArray row = rows.getJSONArray(i);
                JSONObject jsonObject = new JSONObject(true);
                for (int j = 0; j < row.size(); j++) {
                    // 同源 fastjson 1 的 getString：非 null 取 toString（宿主 fastjson 2 兼容包会把嵌套对象转成 JSON 文本）
                    Object value = row.get(j);
                    jsonObject.put(columns.getJSONObject(j).getString("name"), value == null ? null : value.toString());
                }
                result.add(jsonObject);
            }
        } catch (RuntimeException ex) {
            throw exception(AJ_DATA_SET_RESULT_PARSE_FAILED, StrUtil.maxLength(String.valueOf(ex.getMessage()), 200));
        }
        return result;
    }

    // ========== 发出请求 ==========

    /**
     * 发出请求，同源 restTemplate.exchange(..., Object.class)：按响应 Content-Type 转换响应体
     *
     * @param url     参数替换之后的地址
     * @param method  请求方式
     * @param headers 参数替换之后的请求头，可为 null
     * @param body    请求体，可为 null；只在 POST、PUT、PATCH 时发送
     * @return 响应体：JSON 对象为 Map，数组为 List，字符串、数字、布尔原样；空响应体为 null
     */
    public Object execute(String url, String method, Map<String, String> headers, String body) {
        return execute(url, method, headers, body, Object.class);
    }

    /**
     * 发出请求，按指定类型转换响应体；同源 Elasticsearch SQL 用 JSONObject 接收
     *
     * @param url          参数替换之后的地址
     * @param method       请求方式
     * @param headers      参数替换之后的请求头，可为 null
     * @param body         请求体，可为 null；只在 POST、PUT、PATCH 时发送
     * @param responseType 响应体类型
     * @return 响应体；空响应体为 null
     */
    public <T> T execute(String url, String method, Map<String, String> headers, String body, Class<T> responseType) {
        // 1. 校验地址、请求方式
        URI uri = parseUri(url);
        String upperMethod = StrUtil.nullToEmpty(method).trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_METHODS.contains(upperMethod)) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求方式只支持 " + String.join("、", ALLOWED_METHODS));
        }

        // 2. 请求头、请求体：请求体只随 POST、PUT、PATCH 发送，null 按空串
        boolean withBody = BODY_METHODS.contains(upperMethod);
        HttpEntity<String> request = new HttpEntity<>(withBody ? StrUtil.nullToEmpty(body) : null, buildHeaders(headers, withBody));

        // 3. 发出请求：按 Content-Type 转换响应体；失败都按连接失败返回，信息不带请求地址
        try {
            return restTemplate.exchange(uri, HttpMethod.valueOf(upperMethod), request, responseType).getBody();
        } catch (RestClientResponseException ex) {
            // 3.1 4xx、5xx：同 Spring 5 的格式「状态码 状态描述: "响应体"」，Spring 6 的信息还带请求地址
            String responseBody = ex.getResponseBodyAsString();
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(ex.getStatusCode().value() + " " + ex.getStatusText()
                    + ": " + (responseBody.isEmpty() ? "[no body]" : "\"" + responseBody + "\"")));
        } catch (ResourceAccessException ex) {
            // 3.2 IO 异常（连接被拒、超时等）：只取异常本身的信息，RestTemplate 的信息带完整地址
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            log.warn("[execute][HTTP 请求失败：{}]", cause.getMessage());
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(StrUtil.blankToDefault(cause.getMessage(), cause.getClass().getSimpleName())));
        } catch (RestClientException ex) {
            // 3.3 响应体无法转换：Content-Type 不是 JSON、JSON 不合法等；附上最内层原因（Spring 5 的信息里有，Spring 6 不再拼接）
            String message = ex.getMessage();
            Throwable root = ex.getMostSpecificCause();
            if (root != ex && StrUtil.isNotBlank(root.getMessage())) {
                message = message + "; " + root.getMessage();
            }
            throw exception(AJ_DATA_SOURCE_CONNECTION_FAILED, brief(message));
        }
    }

    /**
     * 请求头 Accept（名称不区分大小写）是否允许文本：其中有 text 类型（如 text/html、text/plain、text/*）且 q 大于 0 的媒体类型。
     * 允许时 HTTP 数据集取数、HTTP 数据源测试连接都按 String 接收响应体，不看响应的 Content-Type（参考上游 AJ-Report PR !118）；
     * 不允许时同源，只认 JSON 响应。*&#47;* 等非 text 类型、q=0、Accept 不合法都按不允许
     *
     * @param headers 参数替换之后的请求头，可为 null
     */
    public static boolean acceptsText(Map<String, String> headers) {
        if (headers == null) {
            return false;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (!HttpHeaders.ACCEPT.equalsIgnoreCase(entry.getKey()) || StrUtil.isBlank(entry.getValue())) {
                continue;
            }
            try {
                for (MediaType mediaType : MediaType.parseMediaTypes(entry.getValue())) {
                    if ("text".equalsIgnoreCase(mediaType.getType()) && mediaType.getQualityValue() > 0) {
                        return true;
                    }
                }
            } catch (IllegalArgumentException ex) { // InvalidMediaTypeException：Accept 不合法，同没有设置
                log.debug("[acceptsText][Accept({}) 不合法：{}]", entry.getValue(), ex.getMessage());
            }
        }
        return false;
    }

    /**
     * 请求头：调用方的优先，名称为空的不发送，值为 null 的按空串；Content-Type 只随请求体发送，空白同没有设置；
     * 再补上调用方没传的默认请求头。Accept 由 RestTemplate 按响应类型设置，调用方传了时以调用方为准
     */
    private static HttpHeaders buildHeaders(Map<String, String> headers, boolean withBody) {
        HttpHeaders requestHeaders = new HttpHeaders();
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (StrUtil.isBlank(entry.getKey())) {
                    continue;
                }
                String value = StrUtil.nullToEmpty(entry.getValue());
                if (HttpHeaders.CONTENT_TYPE.equalsIgnoreCase(entry.getKey())) {
                    if (!withBody || StrUtil.isBlank(value)) {
                        continue; // 没有设置时由 StringHttpMessageConverter 补 text/plain;charset=UTF-8
                    }
                    try {
                        MediaType.parseMediaType(value);
                    } catch (InvalidMediaTypeException ex) {
                        throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求头 Content-Type 不合法");
                    }
                }
                requestHeaders.set(entry.getKey(), value);
            }
        }
        for (String[] header : DEFAULT_HEADERS) {
            if (!requestHeaders.containsKey(header[0])) {
                requestHeaders.set(header[0], header[1]);
            }
        }
        return requestHeaders;
    }

    /**
     * 错误信息：压缩空白并限长
     */
    private static String brief(String message) {
        return StrUtil.maxLength(StrUtil.nullToEmpty(message).replaceAll("\\s+", " ").trim(), MAX_ERROR_LENGTH);
    }

    /**
     * 响应体大小限制：配置了 max-response-bytes 时，把最终响应体（重定向、解压之后）完整读进不超过上限的缓存，
     * 再交给 RestTemplate 转换；超过上限时抛出 AJ_HTTP_RESPONSE_TOO_LARGE，4xx、5xx 的响应体同样受限。
     * 不能边转换边计数：Jackson 读完根节点就停，剩余内容在关闭响应时被读掉、不计数。上限按每次请求时的配置读取
     */
    private ClassicHttpResponse limitResponse(ClassicHttpRequest request, ExecChain.Scope scope, ExecChain chain)
            throws IOException, HttpException {
        ClassicHttpResponse response = chain.proceed(request, scope);
        int maxBytes = properties.getHttp().getMaxResponseBytes();
        org.apache.hc.core5.http.HttpEntity entity = response.getEntity();
        if (maxBytes <= 0 || entity == null) {
            return response;
        }
        InputStream in = null;
        byte[] content;
        try {
            // 1. Content-Length 已超过上限时不读
            if (entity.getContentLength() > maxBytes) {
                throw exception(AJ_HTTP_RESPONSE_TOO_LARGE, maxBytes);
            }
            // 2. 读到末尾，累计超过上限立即停止；读完后关闭，连接归还连接池
            in = entity.getContent();
            content = in != null ? readLimited(in, maxBytes) : new byte[0];
            if (in != null) {
                in.close();
            }
        } catch (IOException | RuntimeException ex) {
            // 3. 超限、读取失败：先关闭连接、不再复用，避免关闭流时把剩余内容读完
            scope.execRuntime.discardEndpoint();
            IoUtil.close(in);
            throw ex;
        }
        // 4. 换成缓存的响应体；Content-Type 等由 RestTemplate 从响应头读取
        response.setEntity(new ByteArrayEntity(content, (ContentType) null));
        return response;
    }

    /**
     * 读取全部内容，累计超过上限时抛出 AJ_HTTP_RESPONSE_TOO_LARGE
     */
    private static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if ((long) out.size() + read > maxBytes) {
                throw exception(AJ_HTTP_RESPONSE_TOO_LARGE, maxBytes);
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    /**
     * 解析请求地址：只校验格式和主机，不限制协议、主机、端口
     */
    private static URI parseUri(String url) {
        // 1. 必填
        if (StrUtil.isBlank(url)) {
            throw exception(AJ_PARAM_REQUIRED, "apiUrl");
        }
        // 2. 先编码非法字符再解析，同 RestTemplate 对字符串地址的处理
        URI uri;
        try {
            uri = new URI(encodeIllegalChars(url.trim()));
        } catch (URISyntaxException ex) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求地址格式不正确");
        }
        // 3. 必须有主机：相对地址、file: 这类没有主机的地址不发送
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(AJ_DATA_SOURCE_CONFIG_INVALID, "请求地址缺少主机");
        }
        return uri;
    }

    /**
     * 地址里 URI 不允许的字符（空格、中文、引号等）按 UTF-8 百分号编码；合法的 %XX 保持不变，其他 % 编码为 %25。
     * 对齐 AJ-Report 的 RestTemplate：字符串地址里未编码的字符由它编码，参数替换进地址的值不需要调用方编码
     */
    static String encodeIllegalChars(String url) {
        StringBuilder builder = null; // 遇到第一个要编码的字符才创建，地址全部合法时原样返回
        for (int i = 0; i < url.length(); i++) {
            // 1. 合法字符、后跟两位十六进制数字的 % 原样保留
            char ch = url.charAt(i);
            boolean keep = isUriChar(ch) || (ch == '%' && i + 2 < url.length()
                    && CharUtil.isHexChar(url.charAt(i + 1)) && CharUtil.isHexChar(url.charAt(i + 2)));
            if (keep) {
                if (builder != null) {
                    builder.append(ch);
                }
                continue;
            }
            // 2. 其余字符按 UTF-8 编码成 %XX；代理对（如 emoji）作为一个字符一起编码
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
     * 长连接保持时间，同 AJ-Report 的 HttpClientConfig#connectionKeepAliveStrategy：
     * 响应头 Keep-Alive 的 timeout（秒）> 目标主机的配置 keep-alive-target-host（主机名不区分大小写）> keep-alive-seconds
     */
    static class AjKeepAliveStrategy implements ConnectionKeepAliveStrategy {

        private final AjReportProperties.Http http;

        AjKeepAliveStrategy(AjReportProperties.Http http) {
            this.http = http;
        }

        @Override
        public TimeValue getKeepAliveDuration(HttpResponse response, HttpContext context) {
            // 1. 响应头 Keep-Alive 的 timeout
            Iterator<HeaderElement> iterator = MessageSupport.iterate(response, HeaderElements.KEEP_ALIVE);
            while (iterator.hasNext()) {
                HeaderElement element = iterator.next();
                if (element.getValue() != null && "timeout".equalsIgnoreCase(element.getName())) {
                    try {
                        return TimeValue.ofSeconds(Long.parseLong(element.getValue()));
                    } catch (NumberFormatException ex) {
                        log.warn("[getKeepAliveDuration][响应头 Keep-Alive 的 timeout 不合法：{}]", element.getValue());
                    }
                }
            }
            // 2. 目标主机单独配置的保持时间
            RouteInfo route = context instanceof HttpClientContext ? ((HttpClientContext) context).getHttpRoute() : null;
            Map<String, Integer> targetHosts = http.getKeepAliveTargetHost();
            if (route != null && route.getTargetHost() != null && targetHosts != null) {
                String hostName = route.getTargetHost().getHostName();
                for (Map.Entry<String, Integer> entry : targetHosts.entrySet()) {
                    if (entry.getValue() != null && hostName.equalsIgnoreCase(entry.getKey())) {
                        return TimeValue.ofSeconds(entry.getValue());
                    }
                }
            }
            // 3. 默认保持时间
            return TimeValue.ofSeconds(http.getKeepAliveSeconds());
        }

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
