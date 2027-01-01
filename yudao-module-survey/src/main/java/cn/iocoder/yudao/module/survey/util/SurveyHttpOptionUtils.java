package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.annotations.VisibleForTesting;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.HTTP_OPTION_FETCH_FAIL;

/**
 * 外部接口选项工具类：校验配置、安全地请求外部接口，并将响应转换为选项
 *
 * 接口地址由问卷设计人员填写，只允许访问公网，避免借服务器探测内网或读取云主机元数据
 *
 * @author 芋道源码
 */
@UtilityClass
@Slf4j
public class SurveyHttpOptionUtils {

    /**
     * 单题动态选项的数量上限，超过时只取前面的选项
     */
    public static final int MAX_OPTION_COUNT = 500;
    /**
     * 动态选项 Key 的最大长度
     */
    public static final int MAX_KEY_LENGTH = 200;

    /**
     * 地址的最大长度
     */
    private static final int MAX_URL_LENGTH = 500;
    /**
     * 数据路径的最大长度
     */
    private static final int MAX_DATA_PATH_LENGTH = 200;
    /**
     * 字段名的最大长度
     */
    private static final int MAX_FIELD_LENGTH = 64;
    /**
     * 请求头的数量上限
     */
    private static final int MAX_HEADER_COUNT = 10;
    /**
     * 请求头名称的最大长度
     */
    private static final int MAX_HEADER_NAME_LENGTH = 64;
    /**
     * 请求头内容的最大长度
     */
    private static final int MAX_HEADER_VALUE_LENGTH = 1000;
    /**
     * 请求头名称的格式
     */
    private static final Pattern HEADER_NAME_PATTERN = Pattern.compile("[A-Za-z0-9!#$%&'*+.^_`|~-]+");
    /**
     * 请求头内容的格式，不允许换行与非 ASCII 字符
     */
    private static final Pattern HEADER_VALUE_PATTERN = Pattern.compile("[\\t\\x20-\\x7e]*");
    /**
     * 不允许自定义的请求头，由 HTTP 客户端控制，以小写比较
     */
    private static final List<String> FORBIDDEN_HEADERS = ListUtil.unmodifiable(Arrays.asList(
            "host", "connection", "keep-alive", "content-length", "transfer-encoding", "accept-encoding",
            "te", "trailer", "upgrade", "expect"));

    /**
     * 请求的总超时时间，包含建立连接与读取响应
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    /**
     * 响应体的大小上限，单位字节
     */
    private static final long MAX_BODY_BYTES = 1024 * 1024;

    /**
     * HTTP 客户端：不跟随重定向、不使用代理；建立连接时只使用校验过的公网地址，避免校验后域名又解析到内网
     */
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false).proxy(Proxy.NO_PROXY)
            .dns(SurveyHttpOptionUtils::resolvePublicAddressList)
            .callTimeout(TIMEOUT).connectTimeout(TIMEOUT).readTimeout(TIMEOUT).build();

    // ========== 配置 ==========

    /**
     * 规范化配置：去除首尾空白，并补齐默认的字段名
     *
     * @param config 配置，不会被修改
     * @return 新的配置
     */
    public static SurveyHttpOptionConfig normalizeConfig(SurveyHttpOptionConfig config) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (config.getHeaders() != null) {
            config.getHeaders().forEach((name, value) -> {
                if (StrUtil.isNotBlank(name)) {
                    headers.put(name.trim(), StrUtil.nullToEmpty(value).trim());
                }
            });
        }
        return new SurveyHttpOptionConfig().setUrl(StrUtil.trim(config.getUrl()))
                .setDataPath(StrUtil.trimToNull(config.getDataPath()))
                .setLabelField(StrUtil.blankToDefault(StrUtil.trim(config.getLabelField()),
                        SurveyHttpOptionConfig.DEFAULT_LABEL_FIELD))
                .setValueField(StrUtil.blankToDefault(StrUtil.trim(config.getValueField()),
                        SurveyHttpOptionConfig.DEFAULT_VALUE_FIELD))
                .setHeaders(headers.isEmpty() ? null : headers);
    }

    /**
     * 获得配置的长度与数量错误；编辑中的草稿允许配置不完整，但不能过大
     *
     * @param config 配置
     * @return 错误原因，符合时返回 null
     */
    public static String getConfigSizeError(SurveyHttpOptionConfig config) {
        if (StrUtil.length(config.getUrl()) > MAX_URL_LENGTH) {
            return "地址长度不能超过 " + MAX_URL_LENGTH;
        }
        if (StrUtil.length(config.getDataPath()) > MAX_DATA_PATH_LENGTH) {
            return "数据路径长度不能超过 " + MAX_DATA_PATH_LENGTH;
        }
        if (StrUtil.length(config.getLabelField()) > MAX_FIELD_LENGTH
                || StrUtil.length(config.getValueField()) > MAX_FIELD_LENGTH) {
            return "字段名长度不能超过 " + MAX_FIELD_LENGTH;
        }
        if (config.getHeaders() == null) {
            return null;
        }
        if (config.getHeaders().size() > MAX_HEADER_COUNT) {
            return "请求头不能超过 " + MAX_HEADER_COUNT + " 个";
        }
        for (Map.Entry<String, String> header : config.getHeaders().entrySet()) {
            if (StrUtil.length(header.getKey()) > MAX_HEADER_NAME_LENGTH
                    || StrUtil.length(header.getValue()) > MAX_HEADER_VALUE_LENGTH) {
                return "请求头名称不能超过 " + MAX_HEADER_NAME_LENGTH + " 个字符，内容不能超过 "
                        + MAX_HEADER_VALUE_LENGTH + " 个字符";
            }
        }
        return null;
    }

    /**
     * 获得配置的错误；只检查配置自身，不解析域名，也不发送请求
     *
     * @param config 配置，可为空
     * @return 错误原因，符合时返回 null
     */
    public static String getConfigError(SurveyHttpOptionConfig config) {
        if (config == null || StrUtil.isBlank(config.getUrl())) {
            return "地址不能为空";
        }
        // 1. 地址；与发送请求时使用相同的解析方法，避免校验的主机与实际访问的主机不一致
        HttpUrl httpUrl = HttpUrl.parse(config.getUrl());
        if (httpUrl == null) {
            return "地址仅支持 http 或 https";
        }
        if (!httpUrl.username().isEmpty() || !httpUrl.password().isEmpty()) {
            return "地址不能包含账号密码";
        }
        if (isForbiddenHost(httpUrl.host())) {
            return "地址不能是内网地址";
        }
        // 2. 字段名
        if (StrUtil.hasBlank(config.getLabelField(), config.getValueField())) {
            return "文案字段与值字段不能为空";
        }
        // 3. 请求头
        if (config.getHeaders() != null) {
            for (Map.Entry<String, String> header : config.getHeaders().entrySet()) {
                if (!HEADER_NAME_PATTERN.matcher(header.getKey()).matches()
                        || !HEADER_VALUE_PATTERN.matcher(StrUtil.nullToEmpty(header.getValue())).matches()) {
                    return "请求头「" + header.getKey() + "」格式不正确";
                }
                String name = header.getKey().toLowerCase(Locale.ROOT);
                if (FORBIDDEN_HEADERS.contains(name) || name.startsWith("proxy-")) {
                    return "请求头「" + header.getKey() + "」不支持自定义";
                }
            }
        }
        return getConfigSizeError(config);
    }

    /**
     * 判断地址是否指向内网，会解析域名；域名无法解析时视为否，由请求时提示
     *
     * @param url 地址，须已通过 {@link #getConfigError(SurveyHttpOptionConfig)} 检查
     * @return 是否指向内网
     */
    public static boolean isIntranetUrl(String url) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(HttpUrl.parse(url).host());
            return !Arrays.stream(addresses).allMatch(SurveyHttpOptionUtils::isPublicAddress);
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /**
     * 构建缓存键；配置相同时，不同题目、问卷共用缓存
     *
     * @param config 规范化后的配置
     * @return SHA-256 摘要，不会暴露请求头中的令牌
     */
    public static String buildCacheKey(SurveyHttpOptionConfig config) {
        Map<String, String> headers = config.getHeaders() != null ? new TreeMap<>(config.getHeaders()) : null;
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(config.getUrl(), config.getDataPath(),
                config.getLabelField(), config.getValueField(), headers)));
    }

    // ========== 地址安全 ==========

    /**
     * 判断主机是否为 localhost 或内网 IP；其它域名在请求时解析后再校验
     */
    private static boolean isForbiddenHost(String host) {
        if (StrUtil.equalsIgnoreCase(host, "localhost") || StrUtil.endWithIgnoreCase(host, ".localhost")) {
            return true;
        }
        // 只有 IP 才会包含冒号，或全部由数字与点组成
        if (!host.contains(":") && !host.matches("[\\d.]+")) {
            return false;
        }
        try {
            return !isPublicAddress(InetAddress.getByName(host));
        } catch (UnknownHostException e) {
            return true;
        }
    }

    /**
     * 解析域名，任一地址不是公网地址时拒绝访问
     */
    private static List<InetAddress> resolvePublicAddressList(String host) throws UnknownHostException {
        List<InetAddress> addresses = Arrays.asList(InetAddress.getAllByName(host));
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new UnknownHostException("禁止访问内网地址");
            }
        }
        return addresses;
    }

    /**
     * 判断是否为公网地址；回环、内网、链路本地（含云主机元数据）、运营商内网、保留与组播地址都不是
     */
    @VisibleForTesting
    public static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        int third = bytes[2] & 0xFF;
        if (address instanceof Inet4Address) {
            return first != 0 && first < 224
                    && !(first == 100 && second >= 64 && second < 128)
                    && !(first == 192 && second == 0 && third == 0)
                    && !(first == 198 && (second == 18 || second == 19));
        }
        // IPv6 只允许 2000::/3 全球单播地址，并排除能嵌入 IPv4 地址的 6to4（2002::/16）与 Teredo（2001::/32）
        boolean globalUnicast = (first & 0xE0) == 0x20;
        boolean sixToFour = first == 0x20 && second == 0x02;
        boolean teredo = first == 0x20 && second == 0x01 && third == 0 && bytes[3] == 0;
        return globalUnicast && !sixToFour && !teredo;
    }

    // ========== 拉取 ==========

    /**
     * 请求外部接口，获得选项
     *
     * @param config 规范化后的配置
     * @return 选项列表，按响应的顺序，Key 不重复
     */
    public static List<SurveyOption> fetchOptionList(SurveyHttpOptionConfig config) {
        // 1. 校验配置与地址
        String error = getConfigError(config);
        if (error != null) {
            throw exception(HTTP_OPTION_FETCH_FAIL, error);
        }
        if (isIntranetUrl(config.getUrl())) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "地址不能是内网地址");
        }

        // 2. 请求并转换
        return parseOptionList(sendRequest(config), config);
    }

    /**
     * 发送 GET 请求，返回响应内容
     */
    private static String sendRequest(SurveyHttpOptionConfig config) {
        Request.Builder builder = new Request.Builder().url(config.getUrl()).header("Accept", "application/json");
        if (config.getHeaders() != null) {
            config.getHeaders().forEach((name, value) -> builder.header(name, StrUtil.nullToEmpty(value)));
        }
        try (Response response = HTTP_CLIENT.newCall(builder.build()).execute()) {
            if (response.isRedirect()) {
                throw exception(HTTP_OPTION_FETCH_FAIL, "接口返回了重定向，请填写最终地址");
            }
            if (!response.isSuccessful()) {
                throw exception(HTTP_OPTION_FETCH_FAIL, "接口返回状态码 " + response.code());
            }
            // 响应头可能没有长度，也可能是压缩后的长度，因此按实际读取的内容判断大小
            ResponseBody body = response.body();
            if (body.source().request(MAX_BODY_BYTES + 1)) {
                throw exception(HTTP_OPTION_FETCH_FAIL, "接口返回的内容不能超过 1 MB");
            }
            return body.string();
        } catch (UnknownHostException e) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "地址的域名无法解析");
        } catch (InterruptedIOException e) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "请求超时");
        } catch (IOException e) {
            log.warn("[sendRequest][url({}) 请求外部接口失败，原因({})]", SurveyWebhookUtils.maskUrl(config.getUrl()), e.getMessage());
            throw exception(HTTP_OPTION_FETCH_FAIL, "无法连接到接口");
        }
    }

    /**
     * 将响应内容转换为选项
     */
    @VisibleForTesting
    static List<SurveyOption> parseOptionList(String body, SurveyHttpOptionConfig config) {
        // 1. 定位选项数组
        JsonNode node = JsonUtils.parseTreeQuietly(body);
        if (node == null || node.isMissingNode()) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "接口返回的内容不是合法的 JSON");
        }
        for (String field : StrUtil.splitTrim(config.getDataPath(), '.')) {
            node = node.get(field);
            if (node == null) {
                throw exception(HTTP_OPTION_FETCH_FAIL, "数据路径「" + config.getDataPath() + "」不存在");
            }
        }
        if (!node.isArray()) {
            throw exception(HTTP_OPTION_FETCH_FAIL, StrUtil.isEmpty(config.getDataPath())
                    ? "接口返回的内容不是数组，请填写数据路径" : "数据路径「" + config.getDataPath() + "」对应的内容不是数组");
        }

        // 2. 转换为选项；没有值的忽略
        List<SurveyOption> options = new ArrayList<>();
        for (JsonNode item : node) {
            String key = getFieldText(item, config.getValueField());
            if (StrUtil.isNotBlank(key)) {
                options.add(buildOption(key, getFieldText(item, config.getLabelField())));
            }
        }
        if (options.isEmpty() && !node.isEmpty()) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "没有读取到选项，请检查值字段「" + config.getValueField() + "」是否正确");
        }
        return distinctOptionList(options);
    }

    /**
     * 获得字段的文本，字段不存在、为空，或者是对象、数组时返回 null
     */
    private static String getFieldText(JsonNode item, String field) {
        JsonNode value = item.get(field);
        return value != null && value.isValueNode() && !value.isNull() ? value.asText() : null;
    }

    /**
     * 构建动态选项
     *
     * @param key 选项 Key
     * @param label 纯文本文案，为空时使用选项 Key
     * @return 选项
     */
    public static SurveyOption buildOption(String key, String label) {
        // 选项文案按富文本展示，外部的纯文本需要转义，避免被当作标签执行
        return new SurveyOption().setKey(key)
                .setLabel(SurveyTextUtils.escapeHtml(StrUtil.blankToDefault(label, key)));
    }

    /**
     * 选项按 Key 去重并保持顺序，忽略 Key 过长的选项，数量不超过上限
     */
    public static List<SurveyOption> distinctOptionList(List<SurveyOption> options) {
        Map<String, SurveyOption> optionMap = new LinkedHashMap<>();
        for (SurveyOption option : options) {
            if (option.getKey().length() <= MAX_KEY_LENGTH) {
                optionMap.putIfAbsent(option.getKey(), option);
            }
        }
        return CollUtil.sub(new ArrayList<>(optionMap.values()), 0, MAX_OPTION_COUNT);
    }

}
