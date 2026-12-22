package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.net.FormUrlencoded;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MCP_PLACEHOLDER_NOT_ALLOWED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MCP_PLACEHOLDER_NOT_RESOLVED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MCP_URL_NOT_ALLOWED;

/**
 * AI MCP 工具类：${NAME} 占位符校验与解析、错误信息脱敏、远程地址校验与脱敏
 *
 * @author 芋道源码
 */
public class AiMcpUtils {

    /**
     * 占位符：匹配到第一个 }，嵌套写法（例如 ${A:${B}}）会得到带 ${ 的名称，被名称规则拒绝
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]*)}");
    /**
     * 合法的占位符内容：变量名，可带 :默认值（默认值不能再含 ${ }）
     */
    private static final Pattern PLACEHOLDER_BODY = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)(:[^${}]*)?$");
    /**
     * 参与脱敏的秘密值最短长度：过短的值（例如 "1"）会把正常文案误替换
     */
    private static final int SECRET_MIN_LENGTH = 4;
    /**
     * 错误信息的最大长度
     */
    private static final int ERROR_MAX_LENGTH = 300;
    /**
     * 带认证方案的请求头值：Bearer xxx、Basic xxx、Token xxx，服务端可能只回显后面的凭证
     */
    private static final Pattern AUTH_SCHEME_VALUE = Pattern.compile("(?i)^(?:bearer|basic|token)\\s+(\\S+)$");
    /**
     * 值不是秘密的公开请求头（小写）：只列已知的协商类请求头，自定义请求头一律当作秘密
     */
    private static final Set<String> PUBLIC_HEADER_NAMES = ImmutableSet.of("accept", "accept-charset", "accept-encoding",
            "accept-language", "cache-control", "connection", "content-type", "user-agent", "mcp-protocol-version");

    /**
     * 地址里的用户信息：https://user:pass@host
     */
    private static final Pattern URL_USER_INFO = Pattern.compile("(?i)(https?://)[^/\\s@\"']+@");
    /**
     * 地址的查询参数
     */
    private static final Pattern URL_QUERY = Pattern.compile("(https?://[^\\s?#\"'<>]+)\\?[^\\s\"'<>]*");
    /**
     * 键值形式的凭证：query 里的 key / token，或 JSON、Header 文本里的 authorization 等
     */
    private static final Pattern KEY_VALUE_SECRET = Pattern.compile(
            "(?i)((?:api[_-]?key|access[_-]?token|token|secret|password|passwd|authorization|x-api-key|key|sign|signature)\"?\\s*[=:]\\s*\"?)(?:(?:bearer|basic)\\s+)?[^\\s&\"',;}]+");

    // ========== 占位符 ==========

    /**
     * 校验文本里的占位符：只允许引用指定前缀的环境变量，不允许读取其他服务端配置（例如数据库密码）
     *
     * @param text     待校验的文本（地址、请求头值、config JSON 等）
     * @param prefixes 允许的变量名前缀
     */
    public static void validatePlaceholders(String text, List<String> prefixes) {
        validatePlaceholders(text, prefixes, MCP_PLACEHOLDER_NOT_ALLOWED);
    }

    /**
     * 校验文本里的占位符，不允许时抛出指定错误码（入参：占位符内容、允许的前缀）；模型供应商等其他领域复用
     *
     * @param text       待校验的文本
     * @param prefixes   允许的变量名前缀
     * @param notAllowed 不允许时的错误码
     */
    public static void validatePlaceholders(String text, List<String> prefixes, ErrorCode notAllowed) {
        if (StrUtil.isEmpty(text) || !text.contains("${")) {
            return;
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            checkPlaceholder(matcher.group(1), prefixes, notAllowed);
        }
        // 没有闭合的 ${，或嵌套的 ${：按不允许处理
        if (PLACEHOLDER.matcher(text).replaceAll("").contains("${")) {
            throw exception(notAllowed, "${", joinPrefixes(prefixes));
        }
    }

    /**
     * 解析文本里的占位符：先校验前缀，再通过 resolver 取值；变量未定义时抛出明确错误（只含变量名，不含任何值）
     *
     * @param text     待解析的文本
     * @param prefixes 允许的变量名前缀
     * @param resolver 变量名 → 值；未定义返回 null
     * @return 解析后的文本；不含占位符时原样返回
     */
    public static String resolvePlaceholders(String text, List<String> prefixes, Function<String, String> resolver) {
        return resolvePlaceholders(text, prefixes, resolver, MCP_PLACEHOLDER_NOT_ALLOWED, MCP_PLACEHOLDER_NOT_RESOLVED);
    }

    /**
     * 解析文本里的占位符，错误码由调用方指定（不允许：占位符内容、前缀；未定义：变量名）
     *
     * @param text        待解析的文本
     * @param prefixes    允许的变量名前缀；为 null 时不限前缀
     * @param resolver    变量名 → 值；未定义返回 null
     * @param notAllowed  不允许时的错误码
     * @param notResolved 未定义时的错误码
     * @return 解析后的文本；不含占位符时原样返回
     */
    public static String resolvePlaceholders(String text, List<String> prefixes, Function<String, String> resolver,
                                             ErrorCode notAllowed, ErrorCode notResolved) {
        if (StrUtil.isEmpty(text) || !text.contains("${")) {
            return text;
        }
        validatePlaceholders(text, prefixes, notAllowed);
        Matcher matcher = PLACEHOLDER.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String body = matcher.group(1);
            Matcher bodyMatcher = PLACEHOLDER_BODY.matcher(body);
            bodyMatcher.matches(); // validatePlaceholders 已保证匹配
            String name = bodyMatcher.group(1);
            String defaultValue = bodyMatcher.group(2) != null ? bodyMatcher.group(2).substring(1) : null;
            String value = resolver.apply(name);
            if (value == null) {
                value = defaultValue;
            }
            if (value == null) {
                throw exception(notResolved, name);
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * 校验占位符的变量名合法，且符合允许的前缀
     */
    private static void checkPlaceholder(String body, List<String> prefixes, ErrorCode notAllowed) {
        // prefixes 为 null 表示不限前缀，只要求是合法的变量名
        Matcher bodyMatcher = PLACEHOLDER_BODY.matcher(body);
        if (!bodyMatcher.matches()
                || (prefixes != null && prefixes.stream().noneMatch(bodyMatcher.group(1)::startsWith))) {
            throw exception(notAllowed, StrUtil.maxLength(body, 40), joinPrefixes(prefixes));
        }
    }

    /**
     * 拼接允许的前缀，用于错误提示
     */
    private static String joinPrefixes(List<String> prefixes) {
        return CollUtil.isEmpty(prefixes) ? "（未开放）" : String.join("、", prefixes);
    }

    // ========== 脱敏 ==========

    /**
     * 脱敏错误信息：去掉已知的秘密值（解析后的请求头、环境变量、地址）、地址里的用户信息与查询参数、
     * Authorization / token / apiKey 等键值、Bearer 值，并限制长度
     *
     * @param text    错误信息
     * @param secrets 已知的秘密值
     * @return 脱敏后的信息；入参为空时返回空字符串
     */
    public static String sanitize(String text, List<String> secrets) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String result = redactSecrets(text, secrets);
        result = URL_USER_INFO.matcher(result).replaceAll("$1***@");
        // 地址的查询参数整段去掉（常带 key、token）
        result = URL_QUERY.matcher(result).replaceAll("$1");
        result = KEY_VALUE_SECRET.matcher(result).replaceAll("$1***");
        // Bearer、通用凭证、控制字符、长度：复用通用脱敏
        return AiSanitizerUtils.sanitizeMessage(result, ERROR_MAX_LENGTH);
    }

    /**
     * 只替换已知的秘密值（请求头值、环境变量值等）及其等价写法，不改动其他内容；用于工具调用结果，
     * 避免 MCP 服务把我们发送的凭证回显给模型、落库展示
     *
     * @param text    文本
     * @param secrets 已知的秘密值
     * @return 替换后的文本；入参为空时原样返回
     */
    public static String redactSecrets(String text, List<String> secrets) {
        if (StrUtil.isEmpty(text) || CollUtil.isEmpty(secrets)) {
            return text;
        }
        // 1. 展开每个秘密值的等价写法
        Set<String> values = new LinkedHashSet<>();
        secrets.forEach(secret -> addSecretVariants(values, secret));
        // 2. 过短的值不参与替换，其余复用通用的秘密值替换（长的先替换）
        return AiSanitizerUtils.redactSecrets(text, values.stream()
                .filter(secret -> StrUtil.length(secret) >= SECRET_MIN_LENGTH).collect(Collectors.toList()));
    }

    /**
     * 添加秘密值的等价写法：原值、去掉 Bearer 等认证方案后的凭证，以及它们的 URL 编码、解码形式；
     * 服务端回显时可能只回显令牌，或换了编码（例如地址里的查询参数值解码后回显）
     */
    private static void addSecretVariants(Set<String> values, String secret) {
        if (StrUtil.isBlank(secret)) {
            return;
        }
        Matcher matcher = AUTH_SCHEME_VALUE.matcher(secret.trim());
        List<String> bases = matcher.matches() ? ImmutableList.of(secret, matcher.group(1)) : ImmutableList.of(secret);
        for (String base : bases) {
            values.add(base);
            values.add(FormUrlencoded.ALL.encode(base, StandardCharsets.UTF_8));
            try {
                values.add(URLDecoder.decode(base, StandardCharsets.UTF_8.name()));
            } catch (IllegalArgumentException | UnsupportedEncodingException ignore) {
                // 不是合法的 URL 编码（例如单独的 %），没有解码形式
            }
        }
    }

    /**
     * 是否为值不是秘密的公开请求头（Accept、Content-Type 等）：这类值（例如 application/json）不参与脱敏，避免误替换正常结果
     *
     * @param name 请求头名称
     * @return 是否公开；自定义请求头返回 false
     */
    public static boolean isPublicHeader(String name) {
        return name != null && PUBLIC_HEADER_NAMES.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    // ========== 远程地址 ==========

    /**
     * 校验远程 MCP 地址：只允许 http / https，不允许在地址里携带用户名、密码
     *
     * MCP 由有权限的用户登记，允许访问内网服务，不做地址分类限制
     *
     * @param url 服务地址（已解析占位符）
     */
    public static void validateRemoteUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw exception(MCP_URL_NOT_ALLOWED, "地址格式不正确");
        }
        String scheme = uri.getScheme();
        if (!StrUtil.equalsIgnoreCase("http", scheme) && !StrUtil.equalsIgnoreCase("https", scheme)) {
            throw exception(MCP_URL_NOT_ALLOWED, "只支持 http / https");
        }
        if (StrUtil.isBlank(uri.getHost())) {
            throw exception(MCP_URL_NOT_ALLOWED, "缺少主机名");
        }
        if (uri.getRawUserInfo() != null) {
            throw exception(MCP_URL_NOT_ALLOWED, "地址不允许携带用户名、密码，请改用请求头");
        }
    }

    /**
     * 地址脱敏：只保留 协议://主机:端口/路径，去掉用户信息、查询参数；用于控制台、列表展示
     *
     * @param url 服务地址
     * @return 脱敏后的地址
     */
    public static String maskUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        try {
            URI uri = URI.create(url);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return StrUtil.subBefore(url, "?", false);
            }
            return new URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(), null, null).toString();
        } catch (Exception e) {
            return StrUtil.subBefore(url, "?", false);
        }
    }

}
