package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.net.URI;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.API_CONFIG_PLACEHOLDER_NOT_RESOLVED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_URL_NOT_ALLOWED;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_HEADERS_INVALID;

/**
 * AI 通用工具类：动态配置占位符、请求 Header、长期记忆文本
 *
 * @author 芋道源码
 */
@Slf4j
public class AiCommonUtils {

    /**
     * 请求 Header 序列化后的最大长度
     */
    private static final int HEADERS_MAX_LENGTH = 2000;
    /**
     * 请求 Header 的会话占位符：发起对话时替换为当前会话编号
     */
    public static final String SESSION_HEADER_PLACEHOLDER = "{session}";

    /**
     * 完整的 Spring 环境变量占位符，例如 ${OPENAI_API_KEY}；不含默认值，不是密钥本身，可以原样返回
     */
    private static final Pattern ENV_PLACEHOLDER = Pattern.compile("^\\$\\{[a-zA-Z_][a-zA-Z0-9_.-]*}$");
    /**
     * 密钥脱敏的掩码
     */
    private static final String API_KEY_MASK = "******";

    /**
     * 密钥脱敏：保留前 3 位、后 4 位；8 位及以下全部隐藏；完整的 ${ENV} 占位符原样返回
     *
     * @param apiKey 密钥
     * @return 脱敏后的密钥
     */
    public static String maskApiKey(String apiKey) {
        if (StrUtil.isEmpty(apiKey) || ENV_PLACEHOLDER.matcher(apiKey).matches()) {
            return apiKey;
        }
        if (apiKey.length() <= 8) {
            return API_KEY_MASK;
        }
        return apiKey.substring(0, 3) + API_KEY_MASK + apiKey.substring(apiKey.length() - 4);
    }

    /**
     * 判断提交的密钥是否表示"不修改"：为空，或等于原密钥的脱敏值
     *
     * @param submitted 提交的密钥
     * @param original  原密钥
     * @return 是否不修改
     */
    public static boolean isApiKeyUnchanged(String submitted, String original) {
        return StrUtil.isEmpty(submitted) || submitted.equals(maskApiKey(original));
    }

    /**
     * 判断资源（技能、MCP、知识库）是否公开可用：启用，且已公开
     *
     * @param status       资源状态
     * @param publicStatus 资源是否公开
     * @return 是否公开可用
     */
    public static boolean isResourcePublic(Integer status, Boolean publicStatus) {
        return CommonStatusEnum.isEnable(status) && Boolean.TRUE.equals(publicStatus);
    }

    /**
     * 判断资源（技能、MCP、知识库）能否被指定用户使用：启用，且已公开或属于该用户
     *
     * 所有者只匹配真实用户：userId 为空时不拥有任何资源，只有公开可用的资源通过
     *
     * @param status       资源状态
     * @param publicStatus 资源是否公开
     * @param ownerId      资源创建用户编号
     * @param userId       使用资源的用户编号（Agent 创建者或会话用户）
     * @return 是否可用
     */
    public static boolean isResourceUsable(Integer status, Boolean publicStatus, Long ownerId, Long userId) {
        return isResourcePublic(status, publicStatus)
                || (CommonStatusEnum.isEnable(status) && userId != null && Objects.equals(ownerId, userId));
    }

    /**
     * 解析 DB 等动态配置里的环境变量占位符，例如 ${OPENAI_API_KEY}、${OPENAI_API_KEY:默认值}
     *
     * 库里只保存占位符，真实密钥留在环境变量；仅在发起调用前解析，响应里仍返回占位符本身。
     * 只读取操作系统环境变量，不读取 spring.datasource.password、yudao.jwt 等配置文件里的服务端配置
     *
     * @param value 待解析的配置值
     * @return 解析后的配置值；不含占位符时原样返回
     */
    public static String resolveSpringPlaceholders(String value) {
        if (StrUtil.isBlank(value) || !StrUtil.contains(value, "${")) {
            return value;
        }
        // 变量未定义时，错误信息只含变量名，不含原值（原值可能夹带密钥）
        return AiMcpUtils.resolvePlaceholders(value, null, AiCommonUtils::getEnvironmentVariable,
                API_CONFIG_PLACEHOLDER_NOT_RESOLVED, API_CONFIG_PLACEHOLDER_NOT_RESOLVED);
    }

    private static String getEnvironmentVariable(String name) {
        ConfigurableEnvironment environment = SpringUtil.getBean(ConfigurableEnvironment.class);
        PropertySource<?> source = environment.getPropertySources()
                .get(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        Object value = source != null ? source.getProperty(name) : null;
        return value != null ? value.toString() : null;
    }

    /**
     * 校验服务端主动访问的供应商地址：仅 http(s)
     *
     * 供应商由管理员配置，允许访问内网（例如本地部署的 Ollama、vLLM），不做地址分类限制
     *
     * @param url 已解析占位符的地址
     */
    public static void validateProviderUrl(String url) {
        URI uri;
        try {
            uri = URI.create(StrUtil.trimToEmpty(url));
        } catch (IllegalArgumentException ex) {
            throw exception(MODEL_PROVIDER_URL_NOT_ALLOWED, "地址格式不正确");
        }
        if (!StrUtil.equalsAnyIgnoreCase(uri.getScheme(), "http", "https") || StrUtil.isBlank(uri.getHost())) {
            throw exception(MODEL_PROVIDER_URL_NOT_ALLOWED, "只支持 http / https 地址");
        }
    }

    /**
     * 规范化拉取模型列表（GET /models）的 OpenAI 兼容接口地址：去掉末尾的 /；只有域名时补 /v1，有路径时保留
     *
     * 注意：只用于拉取模型列表，与模型工厂创建 ChatModel 时的地址规则不同
     *
     * @param baseUrl 接口地址
     * @return 规范化后的地址
     */
    public static String normalizeOpenAiModelListBaseUrl(String baseUrl) {
        String url = StrUtil.removeSuffix(StrUtil.trim(baseUrl), "/");
        try {
            String path = URI.create(url).getPath();
            if (StrUtil.isBlank(path) || "/".equals(path)) {
                url = url + "/v1";
            }
        } catch (Exception e) {
            // 非法 URL 按原值使用，交由后续请求报错
            log.warn("[normalizeOpenAiModelListBaseUrl][接口地址({}) 解析失败，按原值使用]", url, e);
        }
        return url;
    }

    /**
     * 解析 Map 中每个值里的 Spring 占位符，键保持不变
     *
     * @param values 待解析的值
     * @return 解析后的 Map；入参为 null 时返回 null
     */
    public static Map<String, String> resolveSpringPlaceholders(Map<String, String> values) {
        if (values == null) {
            return null;
        }
        Map<String, String> resolved = new LinkedHashMap<>();
        values.forEach((key, value) -> resolved.put(key, resolveSpringPlaceholders(value)));
        return resolved;
    }

    /**
     * 规范化请求 Header，保留输入顺序；不解析环境占位符
     *
     * @param values 请求 Header
     * @return 规范化后的请求 Header；入参为 null 时返回 null
     */
    public static Map<String, String> normalizeHeaders(Map<String, String> values) {
        if (values == null) {
            return null;
        }
        Map<String, String> headers = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        values.forEach((key, value) -> {
            if (StrUtil.isBlank(key) || value == null) {
                throw exception(MODEL_PROVIDER_HEADERS_INVALID);
            }
            String name = key.trim();
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw exception(MODEL_PROVIDER_HEADERS_INVALID);
            }
            headers.put(name, value);
        });
        if (JsonUtils.toJsonString(headers).length() > HEADERS_MAX_LENGTH) {
            throw exception(MODEL_PROVIDER_HEADERS_INVALID);
        }
        return headers;
    }

    /**
     * 请求 Header 是否使用 {session} 占位符
     *
     * @param headers 请求 Header
     * @return 是否使用
     */
    public static boolean usesSessionHeader(Map<String, String> headers) {
        return headers != null && headers.values().stream()
                .anyMatch(value -> StrUtil.contains(value, SESSION_HEADER_PLACEHOLDER));
    }

    /**
     * 构建实际发出的请求 Header：{session} 占位符替换为会话编号；会话编号为空时，跳过带占位符的 Header
     *
     * @param headers   请求 Header，值中的 Spring 占位符需已解析
     * @param sessionId 会话编号，可为空
     * @return 请求 Header，保留输入顺序；不会返回 null
     */
    public static Map<String, String> buildRequestHeaders(Map<String, String> headers, Long sessionId) {
        Map<String, String> result = new LinkedHashMap<>();
        if (headers == null || headers.isEmpty()) {
            return result;
        }
        headers.forEach((key, value) -> {
            if (StrUtil.isBlank(key)) {
                return;
            }
            String headerValue = StrUtil.nullToEmpty(value);
            if (StrUtil.contains(headerValue, SESSION_HEADER_PLACEHOLDER)) {
                if (sessionId == null) {
                    return;
                }
                headerValue = headerValue.replace(SESSION_HEADER_PLACEHOLDER, String.valueOf(sessionId));
            }
            result.put(key.trim(), headerValue);
        });
        return result;
    }

    /**
     * 规范化模型生成的长期记忆 Markdown：修正标题、列表标记，并保证维度标题与内容不在同一行
     *
     * 只按长期记忆的固定维度标题拆行，不拆开 C#、#123、URL 锚点，不把中文破折号视为列表标记
     *
     * @param content  模型输出的记忆
     * @param sections 记忆维度标题
     * @return 规范化后的记忆；为空时原样返回
     */
    public static String normalizeMemoryMarkdown(String content, Collection<String> sections) {
        if (StrUtil.isBlank(content)) {
            return content;
        }
        String text = content.replace("\r\n", "\n").replace("\r", "\n").trim();
        // 1. 行内出现的维度标题另起一行：…文字## 用户画像 → …文字\n## 用户画像
        text = text.replaceAll("([^#\\n])(#{1,6}[ \\t]*(?:" + String.join("|", sections) + "))", "$1\n$2");
        // 2. 标题标记后补空格：#标题 → # 标题（# 后为非 #、非空白，避免把 ## 拆成 # #）
        text = text.replaceAll("(?m)^(#{1,6})(?=[^#\\s])", "$1 ");
        // 3. 维度标题与紧随其后的内容拆行：## 偏好习惯-xxx → ## 偏好习惯\n-xxx
        for (String section : sections) {
            text = text.replaceAll("(?m)(#{1,6} " + section + ")[ \\t]*(?=\\S)", "$1\n");
        }
        // 4. 行内列表项另起一行，仅当前一字符为非 ASCII：…口吻-开场 → …口吻\n- 开场（不把中文破折号 —、– 视为列表标记）
        text = text.replaceAll("([^\\x00-\\x7F])[-*+\\u2022][ \\t]*(?=\\S)", "$1\n- ");
        // 5. 行首列表标记后补空格：-xxx → - xxx（同样不处理中文破折号）
        text = text.replaceAll("(?m)^([-*+\\u2022])(?=\\S)", "$1 ");
        // 6. 不同维度之间空一行
        text = text.replaceAll("(?m)^(#{1,6} )", "\n$1");
        // 7. 合并多余空行
        text = text.replaceAll("\\n{3,}", "\n\n");
        return text.trim();
    }

    /**
     * 去除首尾空白后按字符数截断，不拆开 UTF-16 代理对
     *
     * @param content   内容
     * @param maxLength 最大长度（字符），需大于 0
     * @return 截断后的内容；为空时原样返回
     */
    public static String limitLength(String content, int maxLength) {
        if (StrUtil.isBlank(content)) {
            return content;
        }
        String text = content.trim();
        if (text.length() <= maxLength) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return text.substring(0, end);
    }

}
