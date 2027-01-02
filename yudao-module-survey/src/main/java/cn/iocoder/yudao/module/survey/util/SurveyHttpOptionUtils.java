package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItemProjector;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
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
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
     * 级联题动态选项的最大层级
     */
    public static final int MAX_OPTION_DEPTH = 5;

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
     * HTTP 客户端，只允许访问公网地址
     */
    private static final OkHttpClient HTTP_CLIENT = SurveyNetworkUtils.buildHttpClient(TIMEOUT, false);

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
                .setChildrenField(StrUtil.trimToNull(config.getChildrenField()))
                .setHeaders(headers.isEmpty() ? null : headers);
    }

    /**
     * 规范化题目的外部接口配置：级联题补齐下级字段，其它题型只读取一层
     *
     * @param question 题目，须有外部接口配置，不会被修改
     * @return 新的配置
     */
    public static SurveyHttpOptionConfig normalizeConfig(SurveyQuestion question) {
        SurveyHttpOptionConfig config = normalizeConfig(question.getOptionHttp());
        boolean cascader = SurveyQuestionTypeEnum.CASCADER.getType().equals(question.getType());
        config.setChildrenField(cascader ? StrUtil.emptyToDefault(config.getChildrenField(),
                SurveyHttpOptionConfig.DEFAULT_CHILDREN_FIELD) : null);
        return config;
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
                || StrUtil.length(config.getValueField()) > MAX_FIELD_LENGTH
                || StrUtil.length(config.getChildrenField()) > MAX_FIELD_LENGTH) {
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
        if (SurveyNetworkUtils.isForbiddenHost(httpUrl.host(), false)) {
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
     * 构建缓存键；配置相同时，不同题目、问卷共用缓存
     *
     * @param config 规范化后的配置
     * @return SHA-256 摘要，不会暴露请求头中的令牌
     */
    public static String buildCacheKey(SurveyHttpOptionConfig config) {
        Map<String, String> headers = config.getHeaders() != null ? new TreeMap<>(config.getHeaders()) : null;
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(config.getUrl(), config.getDataPath(),
                config.getLabelField(), config.getValueField(), config.getChildrenField(), headers)));
    }

    // ========== 拉取 ==========

    /**
     * 请求外部接口，获得选项
     *
     * @param config 规范化后的配置
     * @return 选项列表，按响应的顺序，Key 不重复；设置了下级字段时为树形
     */
    public static List<SurveyOption> fetchOptionList(SurveyHttpOptionConfig config) {
        // 1. 校验配置与地址
        String error = getConfigError(config);
        if (error != null) {
            throw exception(HTTP_OPTION_FETCH_FAIL, error);
        }
        if (SurveyNetworkUtils.isForbiddenUrl(config.getUrl(), false)) {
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

        // 2. 转换为选项
        List<SurveyOption> options = buildOptionList(node, config, 1);
        if (options.isEmpty() && !node.isEmpty()) {
            throw exception(HTTP_OPTION_FETCH_FAIL, "没有读取到选项，请检查值字段「" + config.getValueField() + "」是否正确");
        }
        if (config.getChildrenField() == null) {
            return distinctOptionList(options);
        }
        String error = getOptionTreeError(options);
        if (error != null) {
            throw exception(HTTP_OPTION_FETCH_FAIL, error);
        }
        return options;
    }

    /**
     * 将一级数组转换为选项，没有值的忽略；超过最大层级时不再向下读取，由调用方提示
     */
    private static List<SurveyOption> buildOptionList(JsonNode node, SurveyHttpOptionConfig config, int depth) {
        List<SurveyOption> options = new ArrayList<>();
        for (JsonNode item : node) {
            String key = getFieldText(item, config.getValueField());
            if (StrUtil.isBlank(key)) {
                continue;
            }
            SurveyOption option = buildOption(key, getFieldText(item, config.getLabelField()));
            JsonNode children = config.getChildrenField() != null ? item.get(config.getChildrenField()) : null;
            if (children != null && children.isArray() && depth <= MAX_OPTION_DEPTH) {
                List<SurveyOption> childOptions = buildOptionList(children, config, depth + 1);
                option.setChildren(childOptions.isEmpty() ? null : childOptions);
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 获得树形选项的错误；不截断超出的部分，否则上级会变成可以直接选择的末级
     *
     * @param options 树形选项
     * @return 错误原因，符合时返回 null
     */
    public static String getOptionTreeError(List<SurveyOption> options) {
        if (SurveyItemProjector.getDepth(options) > MAX_OPTION_DEPTH) {
            return "级联选项最多支持 " + MAX_OPTION_DEPTH + " 级";
        }
        List<String> keys = new ArrayList<>();
        collectOptionKeys(options, keys);
        if (keys.size() > MAX_OPTION_COUNT) {
            return "级联选项的总数不能超过 " + MAX_OPTION_COUNT + " 个";
        }
        if (CollUtil.contains(keys, key -> key.length() > MAX_KEY_LENGTH)) {
            return "级联选项的值长度不能超过 " + MAX_KEY_LENGTH;
        }
        Set<String> usedKeys = new HashSet<>();
        String duplicateKey = CollUtil.findOne(keys, key -> !usedKeys.add(key));
        return duplicateKey != null ? "级联选项的值「" + duplicateKey + "」重复，各级的值都不能重复" : null;
    }

    /**
     * 收集各级选项的 Key
     */
    private static void collectOptionKeys(List<SurveyOption> options, List<String> keys) {
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            keys.add(option.getKey());
            collectOptionKeys(option.getChildren(), keys);
        }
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
