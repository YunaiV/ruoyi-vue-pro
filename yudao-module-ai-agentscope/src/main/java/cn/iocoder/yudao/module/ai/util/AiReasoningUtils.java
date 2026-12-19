package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 思考（reasoning）档位的工具类
 *
 * 包括平台路由、保存校验、发送时解析档位与思考参数
 *
 * @author 芋道源码
 */
public class AiReasoningUtils {

    /**
     * 关闭思考的档位值；只是约定的名字，实际关闭靠该档的思考参数
     */
    public static final String REASONING_LEVEL_OFF = "off";

    /**
     * 阿里巴巴（DashScope）的思考参数键
     */
    public static final String ALIBABA_ENABLE_THINKING = "enable_thinking";
    public static final String ALIBABA_THINKING_BUDGET = "thinking_budget";

    /**
     * OpenAI 路由中写入强类型字段的键
     */
    public static final String OPENAI_REASONING_EFFORT = "reasoning_effort";

    /**
     * Anthropic 的思考参数键，与 Messages API 的字段同名：thinking、output_config.effort
     */
    public static final String ANTHROPIC_THINKING = "thinking";
    public static final String ANTHROPIC_THINKING_TYPE = "type";
    public static final String ANTHROPIC_THINKING_DISPLAY = "display";
    public static final String ANTHROPIC_THINKING_BUDGET_TOKENS = "budget_tokens";
    public static final String ANTHROPIC_OUTPUT_CONFIG = "output_config";
    public static final String ANTHROPIC_EFFORT = "effort";
    /**
     * Anthropic 的 thinking.type：adaptive 自适应；enabled 旧的预算模式（需 budget_tokens）；disabled 关闭
     */
    public static final String ANTHROPIC_THINKING_ADAPTIVE = "adaptive";
    public static final String ANTHROPIC_THINKING_ENABLED = "enabled";
    public static final String ANTHROPIC_THINKING_DISABLED = "disabled";
    /**
     * Anthropic 的 thinking.display 取值
     */
    private static final Set<String> ANTHROPIC_THINKING_DISPLAYS = SetUtils.asSet("summarized", "omitted");
    /**
     * Anthropic 的 output_config.effort 取值（anthropic-java 3.8.0 的 OutputConfig.Effort），各型号支持的档位不同，由 API 校验
     */
    private static final Set<String> ANTHROPIC_EFFORTS = SetUtils.asSet("low", "medium", "high", "xhigh", "max");
    /**
     * Anthropic 预算模式 budget_tokens 的下限
     */
    private static final int ANTHROPIC_THINKING_BUDGET_MIN = 1024;

    /**
     * Ollama 的思考参数键，与 /api/chat 的 think 字段同名：布尔值，或 low / medium / high
     */
    public static final String OLLAMA_THINK = "think";
    private static final Set<String> OLLAMA_THINK_LEVELS = SetUtils.asSet("low", "medium", "high");

    /**
     * HTTP 路由顶层禁止的键：由 SDK 负责，思考参数改了会破坏请求
     */
    private static final Set<String> REASONING_HTTP_FORBIDDEN_KEYS = SetUtils.asSet(
            "model", "messages", "stream", "stream_options", "tools", "tool_choice");

    /**
     * OpenAI 路由禁止的键：与 Chat Completions 请求的已有字段同名。OpenAiChatModel 基于 openai-java 的
     * ChatCompletionCreateParams 构建请求，extraBody 通过 additionalBodyProperties 追加到请求体顶层，同名会与已有字段冲突。
     * reasoning_effort 单独写入 OpenAiChatOptions 的 reasoningEffort，不在此列
     */
    private static final Set<String> REASONING_OPENAI_FORBIDDEN_KEYS = SetUtils.asSet(
            "audio", "frequency_penalty", "logit_bias", "logprobs", "max_completion_tokens", "max_tokens",
            "messages", "metadata", "modalities", "model", "n", "parallel_tool_calls", "presence_penalty",
            "prompt_cache_key", "response_format", "safety_identifier", "seed", "service_tier", "stop", "store",
            "stream", "stream_options", "temperature", "tool_choice", "tools", "top_logprobs", "top_p", "user",
            "verbosity", "web_search_options", "extra_body");

    /**
     * 深拷贝思考参数使用的 ObjectMapper：Map 键排序
     */
    private static final ObjectMapper REASONING_CANONICAL_MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private static final TypeReference<LinkedHashMap<String, Object>> REASONING_OPTIONS_TYPE =
            new TypeReference<LinkedHashMap<String, Object>>() {};

    /**
     * 思考参数的落地方式
     */
    public enum ReasoningRoute {

        /**
         * 复用 DeepSeek 客户端的平台：整体作为 DeepSeekChatOptions 的 extraBody，由 SDK 合并到请求体
         */
        HTTP,
        /**
         * OpenAI 兼容客户端：reasoning_effort 写强类型字段，其余键追加到 extraBody
         */
        OPENAI,
        /**
         * 阿里巴巴：只认 enable_thinking、thinking_budget，映射到 DashScope 原生字段
         */
        ALIBABA,
        /**
         * Anthropic：只认 thinking、output_config，映射到 AnthropicChatOptions 原生字段
         */
        ANTHROPIC,
        /**
         * Ollama：只认 think，映射到 OllamaChatOptions 的 ThinkOption
         */
        OLLAMA,
        /**
         * 不支持思考配置
         */
        UNSUPPORTED

    }

    /**
     * 获得平台的思考参数路由：按平台使用的 Spring AI 客户端决定
     *
     * @param platform 平台
     * @return 路由
     */
    public static ReasoningRoute getReasoningRoute(AiPlatformEnum platform) {
        if (platform == null) {
            return ReasoningRoute.UNSUPPORTED;
        }
        // noinspection EnhancedSwitchMigration
        switch (platform) {
            case DEEPSEEK:
            case BYTEDANCE:
            case TENCENT:
            case SILICONFLOW:
            case BAIDU:
            case ZHIPU:
            case IFLYTEK:
            case MINIMAX:
            case MOONSHOT:
            case BAICHUAN:
            case STEPFUN:
            case XIAOMI:
                return ReasoningRoute.HTTP;
            case OPENAI:
            case GROK:
            case GEMINI: // 走 OpenAI 兼容层
            case AZURE: // 复用 OpenAI 客户端（Azure 模式）
                return ReasoningRoute.OPENAI;
            case ALIBABA:
                return ReasoningRoute.ALIBABA;
            case ANTHROPIC:
                return ReasoningRoute.ANTHROPIC;
            case OLLAMA:
                return ReasoningRoute.OLLAMA;
            default:
                return ReasoningRoute.UNSUPPORTED;
        }
    }

    /**
     * 模型是否配置了思考档位；配置为 null、档位为空都视为未配置
     */
    public static boolean isReasoningConfigured(AiModelDO model) {
        return model != null && isReasoningConfigured(model.getReasoningConfig());
    }

    /**
     * 思考配置是否有档位；为 null、档位为空都视为未配置
     */
    public static boolean isReasoningConfigured(AiModelDO.ReasoningConfig config) {
        return config != null && CollUtil.isNotEmpty(config.getLevels());
    }

    // ========== 思考（reasoning）档位：保存 ==========

    /**
     * 校验思考配置的业务规则（创建、更新共用）：模型类型、平台路由、平台与 API 密钥一致、路由的键规则
     *
     * 档位格式、判重、默认档位、思考参数 null 由 AiModelSaveReqVO 校验；未配置（null 或档位为空）时不校验
     *
     * @param platform 模型平台
     * @param apiKeyPlatform API 密钥的平台
     * @param type 模型类型
     * @param config 思考配置
     */
    public static void validateReasoningConfig(AiPlatformEnum platform, AiPlatformEnum apiKeyPlatform, Integer type,
                                               AiModelDO.ReasoningConfig config) {
        validateReasoningConfig(platform, apiKeyPlatform, type, config, false);
    }

    /**
     * 校验思考配置的业务规则，见 {@link #validateReasoningConfig(AiPlatformEnum, AiPlatformEnum, Integer, AiModelDO.ReasoningConfig)}
     *
     * @param responsesRoute 是否走 OpenAI Responses（见 AiModelFactoryImpl#isResponsesRoute）：是时 OPENAI 路由按 Responses 能发送的键校验，
     *                       见 {@link #validateResponsesReasoningOptions}
     */
    public static void validateReasoningConfig(AiPlatformEnum platform, AiPlatformEnum apiKeyPlatform, Integer type,
                                               AiModelDO.ReasoningConfig config, boolean responsesRoute) {
        // 1. 未配置或清空：不做平台相关的校验
        if (!isReasoningConfigured(config)) {
            return;
        }

        // 2. 模型类型、平台路由、平台一致
        if (ObjUtil.notEqual(type, AiModelTypeEnum.CHAT.getType())) {
            throw exception(MODEL_REASONING_CONFIG_INVALID, "只有对话模型可以配置思考");
        }
        ReasoningRoute route = getSupportedReasoningRoute(platform);
        if (platform != apiKeyPlatform) {
            throw exception(MODEL_REASONING_PLATFORM_MISMATCH, platform.getPlatform(),
                    apiKeyPlatform == null ? null : apiKeyPlatform.getPlatform());
        }

        // 3. 逐个档位：思考参数满足路由的键规则
        for (AiModelDO.ReasoningLevel item : config.getLevels()) {
            validateReasoningOptionKeys(route, item.getLevel(), item.getOptions(), responsesRoute);
        }
    }

    /**
     * 校验思考参数能否由 OpenAI Responses 发送：扩展只按白名单构建请求体，发不出的键（含无状态调用不能使用的 store）直接拒绝，
     * 规则见 OpenAiResponsesDelegateChatModel#validateReasoningOptions。保存模型、会话调用前使用（供应商改为官方端点之前保存的配置）
     *
     * @param level   档位值，用于错误提示，可为空
     * @param options 思考参数，可为空
     */
    public static void validateResponsesReasoningOptions(String level, Map<String, Object> options) {
        try {
            OpenAiResponsesDelegateChatModel.validateReasoningOptions(options);
        } catch (IllegalArgumentException ex) {
            throw exception(MODEL_REASONING_CONFIG_INVALID,
                    level != null ? "档位(" + level + ")：" + ex.getMessage() : ex.getMessage());
        }
    }

    /**
     * 按路由校验思考参数的顶层键，避免覆盖 SDK 负责的字段或传入平台不认的字段
     *
     * @param route 平台路由
     * @param level 档位值，用于错误提示
     * @param options 该档位的思考参数
     * @param responsesRoute 是否走 OpenAI Responses，只对 OPENAI 路由生效
     */
    private static void validateReasoningOptionKeys(ReasoningRoute route, String level, Map<String, Object> options,
                                                    boolean responsesRoute) {
        switch (route) {
            case HTTP:
                // HTTP：整体合并到请求体，只禁止 SDK 负责的键
                for (String key : options.keySet()) {
                    if (REASONING_HTTP_FORBIDDEN_KEYS.contains(key)) {
                        throw exception(MODEL_REASONING_CONFIG_INVALID,
                                "档位(" + level + ")的思考参数不能包含 " + key);
                    }
                }
                return;
            case OPENAI:
                if (responsesRoute) {
                    // OPENAI 走 Responses：只能发送扩展白名单内的键（prompt_cache_key 等在 Responses 是合法参数）
                    validateResponsesReasoningOptions(level, options);
                } else {
                    // OPENAI 走 Chat Completions：extraBody 展平到顶层，不能与强类型字段同名
                    for (String key : options.keySet()) {
                        if (REASONING_OPENAI_FORBIDDEN_KEYS.contains(key)) {
                            throw exception(MODEL_REASONING_CONFIG_INVALID,
                                    "档位(" + level + ")的思考参数不能覆盖已有字段：" + key);
                        }
                    }
                }
                // reasoning_effort 写入强类型字段，只能是非空字符串
                Object effort = options.get(OPENAI_REASONING_EFFORT);
                if (effort != null && (!(effort instanceof String) || StrUtil.isBlank((String) effort))) {
                    throw exception(MODEL_REASONING_CONFIG_INVALID,
                            "档位(" + level + ")的 reasoning_effort 必须是非空字符串");
                }
                return;
            case ALIBABA:
                // ALIBABA：映射到 DashScope 原生字段，只认 enable_thinking（必填布尔）、thinking_budget（可选正整数）
                for (String key : options.keySet()) {
                    if (!ALIBABA_ENABLE_THINKING.equals(key) && !ALIBABA_THINKING_BUDGET.equals(key)) {
                        throw exception(MODEL_REASONING_CONFIG_INVALID,
                                "档位(" + level + ")的阿里巴巴思考参数只支持 enable_thinking、thinking_budget，不支持 " + key);
                    }
                }
                if (!(options.get(ALIBABA_ENABLE_THINKING) instanceof Boolean)) {
                    throw exception(MODEL_REASONING_CONFIG_INVALID,
                            "档位(" + level + ")的阿里巴巴思考参数必须包含布尔值 enable_thinking");
                }
                if (options.containsKey(ALIBABA_THINKING_BUDGET)) {
                    Object budget = options.get(ALIBABA_THINKING_BUDGET);
                    if (!(budget instanceof Integer) || (Integer) budget <= 0) {
                        throw exception(MODEL_REASONING_CONFIG_INVALID,
                                "档位(" + level + ")的 thinking_budget 必须是正整数");
                    }
                }
                return;
            case ANTHROPIC:
                // ANTHROPIC：映射到 AnthropicChatOptions 原生字段，只认 thinking、output_config，至少一个
                for (String key : options.keySet()) {
                    if (ObjUtil.notEqual(ANTHROPIC_THINKING, key) && ObjUtil.notEqual(ANTHROPIC_OUTPUT_CONFIG, key)) {
                        throw exception(MODEL_REASONING_CONFIG_INVALID,
                                "档位(" + level + ")的 Anthropic 思考参数只支持 thinking、output_config，不支持 " + key);
                    }
                }
                if (options.isEmpty()) {
                    throw exception(MODEL_REASONING_CONFIG_INVALID,
                            "档位(" + level + ")的 Anthropic 思考参数必须包含 thinking 或 output_config");
                }
                if (options.containsKey(ANTHROPIC_THINKING)) {
                    validateAnthropicThinking(level, options.get(ANTHROPIC_THINKING));
                }
                if (options.containsKey(ANTHROPIC_OUTPUT_CONFIG)) {
                    validateAnthropicOutputConfig(level, options.get(ANTHROPIC_OUTPUT_CONFIG));
                }
                return;
            case OLLAMA:
                // OLLAMA：映射到 ThinkOption，只认 think（必填，布尔值或 low / medium / high）
                for (String key : options.keySet()) {
                    if (!OLLAMA_THINK.equals(key)) {
                        throw exception(MODEL_REASONING_CONFIG_INVALID,
                                "档位(" + level + ")的 Ollama 思考参数只支持 think，不支持 " + key);
                    }
                }
                Object think = options.get(OLLAMA_THINK);
                if (!(think instanceof Boolean) && !(think instanceof String && OLLAMA_THINK_LEVELS.contains(think))) {
                    throw exception(MODEL_REASONING_CONFIG_INVALID,
                            "档位(" + level + ")的 think 必须是布尔值，或 low、medium、high");
                }
                return;
            default:
                throw exception(MODEL_REASONING_CONFIG_INVALID, "不支持的路由");
        }
    }

    /**
     * 校验 Anthropic 的 thinking：adaptive 可带 display；enabled 必须带 budget_tokens，可带 display；disabled 不带其他键
     */
    private static void validateAnthropicThinking(String level, Object value) {
        if (!(value instanceof Map)) {
            throw exception(MODEL_REASONING_CONFIG_INVALID, "档位(" + level + ")的 thinking 必须是对象");
        }
        Map<?, ?> thinking = (Map<?, ?>) value;
        Object type = thinking.get(ANTHROPIC_THINKING_TYPE);
        Set<String> allowedKeys;
        if (ANTHROPIC_THINKING_ADAPTIVE.equals(type)) {
            allowedKeys = SetUtils.asSet(ANTHROPIC_THINKING_TYPE, ANTHROPIC_THINKING_DISPLAY);
        } else if (ANTHROPIC_THINKING_ENABLED.equals(type)) {
            allowedKeys = SetUtils.asSet(ANTHROPIC_THINKING_TYPE, ANTHROPIC_THINKING_DISPLAY, ANTHROPIC_THINKING_BUDGET_TOKENS);
            Object budget = thinking.get(ANTHROPIC_THINKING_BUDGET_TOKENS);
            if (!(budget instanceof Integer) || (Integer) budget < ANTHROPIC_THINKING_BUDGET_MIN) {
                throw exception(MODEL_REASONING_CONFIG_INVALID,
                        "档位(" + level + ")的 thinking.budget_tokens 必须是不小于 " + ANTHROPIC_THINKING_BUDGET_MIN + " 的整数");
            }
        } else if (ANTHROPIC_THINKING_DISABLED.equals(type)) {
            allowedKeys = SetUtils.asSet(ANTHROPIC_THINKING_TYPE);
        } else {
            throw exception(MODEL_REASONING_CONFIG_INVALID,
                    "档位(" + level + ")的 thinking.type 只支持 adaptive、enabled、disabled");
        }
        for (Object key : thinking.keySet()) {
            if (!allowedKeys.contains(key)) {
                throw exception(MODEL_REASONING_CONFIG_INVALID,
                        "档位(" + level + ")的 thinking(" + type + ")不支持 " + key);
            }
        }
        if (thinking.containsKey(ANTHROPIC_THINKING_DISPLAY)
                && !ANTHROPIC_THINKING_DISPLAYS.contains(thinking.get(ANTHROPIC_THINKING_DISPLAY))) {
            throw exception(MODEL_REASONING_CONFIG_INVALID,
                    "档位(" + level + ")的 thinking.display 只支持 summarized、omitted");
        }
    }

    /**
     * 校验 Anthropic 的 output_config：只认 effort（必填）
     */
    private static void validateAnthropicOutputConfig(String level, Object value) {
        if (!(value instanceof Map)) {
            throw exception(MODEL_REASONING_CONFIG_INVALID, "档位(" + level + ")的 output_config 必须是对象");
        }
        Map<?, ?> outputConfig = (Map<?, ?>) value;
        for (Object key : outputConfig.keySet()) {
            if (!ANTHROPIC_EFFORT.equals(key)) {
                throw exception(MODEL_REASONING_CONFIG_INVALID,
                        "档位(" + level + ")的 output_config 只支持 effort，不支持 " + key);
            }
        }
        if (!ANTHROPIC_EFFORTS.contains(outputConfig.get(ANTHROPIC_EFFORT))) {
            throw exception(MODEL_REASONING_CONFIG_INVALID,
                    "档位(" + level + ")的 output_config.effort 只支持 low、medium、high、xhigh、max");
        }
    }

    // ========== 思考（reasoning）档位：发送 ==========

    /**
     * 解析本次生效的思考档位
     *
     * @param model 模型
     * @param requested 请求的档位，可为空
     * @return 生效档位；null 表示模型未配置思考，保持原有行为
     */
    public static String resolveReasoningLevel(AiModelDO model, String requested) {
        if (!isReasoningConfigured(model)) {
            if (StrUtil.isNotEmpty(requested)) {
                throw exception(MODEL_REASONING_NOT_CONFIGURED);
            }
            return null;
        }
        AiModelDO.ReasoningConfig config = model.getReasoningConfig();
        if (StrUtil.isEmpty(requested)) {
            // 保存时已保证非空且在列表中；库里的数据被改坏时报配置错误，不静默回退
            String defaultLevel = config.getDefaultLevel();
            if (StrUtil.isEmpty(defaultLevel) || findReasoningLevel(config, defaultLevel) == null) {
                throw exception(MODEL_REASONING_CONFIG_INVALID, "默认档位不在档位列表中");
            }
            return defaultLevel;
        }
        if (findReasoningLevel(config, requested) == null) {
            throw exception(MODEL_REASONING_LEVEL_NOT_SUPPORTED, requested);
        }
        return requested;
    }

    /**
     * 在思考配置里查找指定的档位
     */
    private static AiModelDO.ReasoningLevel findReasoningLevel(AiModelDO.ReasoningConfig config, String level) {
        if (config == null) {
            return null;
        }
        return CollUtil.findOne(config.getLevels(), item -> item != null && ObjUtil.equals(item.getLevel(), level));
    }

    /**
     * 校验已配置思考的模型，其平台路由仍被支持（例如库里改过平台）
     *
     * @param platform 平台（已校验与 API 密钥一致）
     * @param model 模型
     */
    public static void validateReasoningRoute(AiPlatformEnum platform, AiModelDO model) {
        if (!isReasoningConfigured(model)) {
            return;
        }
        getSupportedReasoningRoute(platform);
    }

    /**
     * 获得平台的思考参数路由；平台不支持时抛出
     */
    private static ReasoningRoute getSupportedReasoningRoute(AiPlatformEnum platform) {
        ReasoningRoute route = getReasoningRoute(platform);
        if (route == ReasoningRoute.UNSUPPORTED) {
            throw exception(MODEL_REASONING_PLATFORM_NOT_SUPPORTED, platform == null ? null : platform.getPlatform());
        }
        return route;
    }

    /**
     * 获得档位对应的思考参数（深拷贝，调用方可以随意修改）
     *
     * @param model 模型
     * @param level 生效档位，可为 null
     * @return 思考参数；level 为 null 时返回 null
     */
    public static Map<String, Object> getReasoningOptions(AiModelDO model, String level) {
        if (level == null) {
            return null;
        }
        AiModelDO.ReasoningLevel item = findReasoningLevel(model.getReasoningConfig(), level);
        if (item == null || item.getOptions() == null) {
            throw exception(MODEL_REASONING_CONFIG_INVALID, "档位(" + level + ")缺少思考参数");
        }
        return deepCopyReasoningOptions(item.getOptions());
    }

    private static Map<String, Object> deepCopyReasoningOptions(Map<String, Object> options) {
        try {
            return REASONING_CANONICAL_MAPPER.readValue(REASONING_CANONICAL_MAPPER.writeValueAsBytes(options), REASONING_OPTIONS_TYPE);
        } catch (IOException e) {
            throw new IllegalArgumentException("思考参数复制失败", e);
        }
    }

}
