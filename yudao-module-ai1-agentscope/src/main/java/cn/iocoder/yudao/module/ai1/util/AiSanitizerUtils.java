package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * AI 脱敏工具：敏感键判定、已知秘密值替换、异常文本与元数据中的 apiKey、Authorization、Bearer token、
 * MCP headers / env 等秘密值脱敏，避免明文落库、展示
 *
 * @author 芋道源码
 */
public class AiSanitizerUtils {

    /**
     * 脱敏后的占位
     */
    public static final String MASK = "***";
    /**
     * 脱敏文本的最大长度
     */
    public static final int TEXT_MAX_LENGTH = 2000;

    /**
     * 键名包含这些片段时，值整体脱敏（小写比较）
     */
    private static final List<String> SENSITIVE_KEY_PARTS = ImmutableList.of("apikey", "api_key", "api-key", "authorization",
            "token", "secret", "password", "passwd", "credential", "cookie");
    /**
     * 键名等于这些值时，Map 下的全部值脱敏（MCP 请求头、STDIO 环境变量）
     */
    private static final Set<String> SECRET_MAP_KEYS = ImmutableSet.of("headers", "env", "environment");

    /**
     * Bearer 认证头的令牌值，例如说 Authorization: Bearer xxx
     */
    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)(bearer\\s+)[^\\s\"',;]+");
    /**
     * 凭证类键值对的值，例如说 api_key=xxx、"access_token": "xxx"、Authorization: Basic xxx
     */
    private static final Pattern KEY_VALUE_PATTERN = Pattern.compile(
            "(?i)([\\w-]*(?:api[_-]?key|authorization|secret|password|passwd|credential|cookie"
                    + "|(?:access|auth|refresh|id|session|api|bearer)[_-]?token|\\btoken)[\\w-]*[\"']?\\s*[:=]\\s*[\"']?)"
                    + "(?:(?:bearer|basic)\\s+)?[^\\s\"',;&}\\]]+");
    /**
     * headers / env / environment 后面的整段对象，例如说 MCP 请求头、STDIO 环境变量
     */
    private static final Pattern SECRET_MAP_PATTERN = Pattern.compile(
            "(?i)([\"']?(?:headers|env|environment)[\"']?\\s*[:=]\\s*)\\{[^{}]*}");
    /**
     * sk- / rk- / pk- 开头的密钥，例如说 OpenAI、Anthropic 的 API Key
     */
    private static final Pattern API_KEY_VALUE_PATTERN = Pattern.compile("\\b(sk|rk|pk)-[A-Za-z0-9_\\-]{8,}");
    /**
     * Google OAuth 访问令牌
     */
    private static final Pattern GOOGLE_TOKEN_PATTERN = Pattern.compile("ya29\\.[A-Za-z0-9_\\-.]+");
    /**
     * data URL 中的 base64 内容：错误信息里可能回显素材
     */
    private static final Pattern DATA_URL_PATTERN = Pattern.compile("data:[^;,\\s\"]*;base64,[A-Za-z0-9+/=]{16,}");
    /**
     * 控制字符：换行、制表符等，错误信息展示前转为空格
     */
    private static final Pattern CONTROL_PATTERN = Pattern.compile("[\\p{Cntrl}]+");

    /**
     * 是否为敏感键：包含即命中（例如说 dbPassword、access_token）
     *
     * @param key 键名
     * @return 是否敏感；为空时返回 false
     */
    public static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        return SENSITIVE_KEY_PARTS.stream().anyMatch(lower::contains);
    }

    /**
     * 只替换已知的秘密值（例如说密钥、请求头值、环境变量值），不改动其他内容；长的秘密值先替换，避免短值是长值的子串时留下残片
     *
     * @param text    文本
     * @param secrets 已知的秘密值，空白值忽略
     * @return 替换后的文本；入参为空时原样返回
     */
    public static String redactSecrets(String text, Collection<String> secrets) {
        if (StrUtil.isEmpty(text) || secrets == null) {
            return text;
        }
        String result = text;
        List<String> sorted = secrets.stream().filter(StrUtil::isNotBlank).distinct()
                .sorted((a, b) -> Integer.compare(b.length(), a.length())).collect(Collectors.toList());
        for (String secret : sorted) {
            result = result.replace(secret, MASK);
        }
        return result;
    }

    /**
     * 脱敏文本，并限制长度 {@link #TEXT_MAX_LENGTH}：headers / env 整段、Bearer 值、凭证键值、sk- 等密钥、Google 令牌、data URL
     *
     * @param text 原文，例如异常信息
     * @return 脱敏后的文本；原文为空时原样返回
     */
    public static String sanitizeText(String text) {
        if (StrUtil.isEmpty(text)) {
            return text;
        }
        String result = SECRET_MAP_PATTERN.matcher(text).replaceAll("$1{" + MASK + "}");
        result = BEARER_PATTERN.matcher(result).replaceAll("$1" + MASK);
        result = KEY_VALUE_PATTERN.matcher(result).replaceAll("$1" + MASK);
        result = API_KEY_VALUE_PATTERN.matcher(result).replaceAll("$1-" + MASK);
        result = GOOGLE_TOKEN_PATTERN.matcher(result).replaceAll("ya29." + MASK);
        result = DATA_URL_PATTERN.matcher(result).replaceAll("data:" + MASK);
        return result.length() > TEXT_MAX_LENGTH ? result.substring(0, TEXT_MAX_LENGTH) : result;
    }

    /**
     * 脱敏服务商、远程服务返回的错误信息：替换已知秘密值，按 {@link #sanitizeText(String)} 脱敏，控制字符转为空格，并限制长度
     *
     * @param text      错误信息
     * @param maxLength 最大长度，超出时截断并追加省略号
     * @param secrets   已知的秘密值
     * @return 脱敏后的信息；入参为空白时返回空字符串
     */
    public static String sanitizeMessage(String text, int maxLength, String... secrets) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String result = ArrayUtil.isEmpty(secrets) ? text : redactSecrets(text, Arrays.asList(secrets));
        result = sanitizeText(result);
        result = CONTROL_PATTERN.matcher(result).replaceAll(" ").trim();
        return StrUtil.maxLength(result, maxLength);
    }

    /**
     * 脱敏元数据：返回脱敏后的新 Map，不修改入参
     *
     * @param metadata 元数据
     * @return 脱敏后的元数据
     */
    public static Map<String, Object> sanitizeMetadata(Map<String, Object> metadata) {
        if (metadata == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        metadata.forEach((key, value) -> result.put(key, sanitizeValue(key, value, false)));
        return result;
    }

    /**
     * 脱敏单个值：数字、布尔保持原样；键敏感或位于秘密 Map 内时按秘密值处理
     */
    @SuppressWarnings("unchecked")
    private static Object sanitizeValue(String key, Object value, boolean secretMap) {
        if (value == null) {
            return null;
        }
        // 情况一：数字、布尔不是秘密值（例如 inputTokens、totalTokens 用量统计），保持原样
        if (value instanceof Number || value instanceof Boolean) {
            return value;
        }
        // 情况二：位于秘密 Map 内，或键敏感，容器保留结构、其它整体打码
        if (secretMap || isSensitiveKey(key)) {
            return value instanceof Map || value instanceof Collection ? sanitizeSecretContainer(value) : MASK;
        }
        // 情况三：Map 逐项递归；键是 headers、env 等时，下一层的值全部按秘密值处理
        if (value instanceof Map) {
            Map<String, Object> result = new LinkedHashMap<>();
            boolean secret = key != null && SECRET_MAP_KEYS.contains(key.toLowerCase(Locale.ROOT));
            ((Map<String, Object>) value).forEach((k, v) -> result.put(k, sanitizeValue(k, v, secret)));
            return result;
        }
        // 情况四：列表逐项递归，列表项没有键名
        if (value instanceof Collection) {
            List<Object> result = new ArrayList<>();
            ((Collection<Object>) value).forEach(item -> result.add(sanitizeValue(null, item, false)));
            return result;
        }
        // 情况五：字符串按文本规则脱敏，其它类型原样保留
        return value instanceof String ? sanitizeText((String) value) : value;
    }

    /**
     * 脱敏敏感键下的容器：保留键名与嵌套结构，叶子值全部替换为占位
     *
     * @param value Map 或 Collection
     * @return 脱敏后的新容器
     */
    @SuppressWarnings("unchecked")
    private static Object sanitizeSecretContainer(Object value) {
        // 情况一：Map 保留键名，嵌套容器递归，其它值打码
        if (value instanceof Map) {
            Map<String, Object> result = new LinkedHashMap<>();
            ((Map<String, Object>) value).forEach((k, v) -> result.put(k, v instanceof Map || v instanceof Collection
                    ? sanitizeSecretContainer(v) : MASK));
            return result;
        }
        // 情况二：Collection 保留项数，嵌套容器递归，其它值打码
        List<Object> result = new ArrayList<>();
        ((Collection<Object>) value).forEach(item -> result.add(item instanceof Map || item instanceof Collection
                ? sanitizeSecretContainer(item) : MASK));
        return result;
    }

}
