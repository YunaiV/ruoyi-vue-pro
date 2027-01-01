package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingChatModel;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * OpenAI 官方端点的模型包装：委托给 AgentScope 的 OpenAIChatModel
 *
 * 只补充两点，其余原样交给原生客户端：
 * 1. 不接受 temperature 的型号及推理强度，发送前去掉 temperature，见 {@link #isTemperatureUnsupported(String, String)}
 * 2. 最大输出 Token 以 max_completion_tokens 发送：官方的推理型号不接受 max_tokens
 *
 * 厂商中转、Azure OpenAI 及其它复用 OpenAI 协议的平台不经过本类，保持原样；规则与 LangChain4j、Spring AI 制品一致
 *
 * @author 芋道源码
 */
public class OpenAiDelegateChatModel extends DelegatingChatModel {

    /**
     * OpenAI 官方端点的主机，含数据驻留端点（如 eu.api.openai.com）
     */
    private static final String OFFICIAL_HOST = "api.openai.com";

    private static final String REASONING_EFFORT_NONE = "none";
    /**
     * 型号标识的日期快照后缀，例如 gpt-5-2025-08-07
     */
    private static final Pattern SNAPSHOT_SUFFIX = Pattern.compile("-\\d{4}-\\d{2}-\\d{2}$");
    /**
     * 全档不接受 temperature 的型号：gpt-6.2-astra、gpt-6.2-sol 全档拒绝；gpt-6-astra、gpt-6.1-sol 不支持 none；
     * gpt-5、gpt-5-mini、gpt-5-nano 任意推理强度都拒绝
     */
    private static final Set<String> TEMPERATURE_UNSUPPORTED_MODELS = SetUtils.asSet(
            "gpt-6.2-astra", "gpt-6.2-sol", "gpt-6-astra", "gpt-6.1-sol",
            "gpt-5", "gpt-5-mini", "gpt-5-nano");
    /**
     * 默认推理强度不为 none 的型号：推理强度为 none 时才接受 temperature
     */
    private static final Set<String> DEFAULT_REASONING_MODELS = SetUtils.asSet(
            "gpt-6.1-terra", "gpt-6-sol", "gpt-6-luna");
    /**
     * 默认推理强度为 none 的型号：指定 none 以外的推理强度时不接受 temperature
     */
    private static final Set<String> DEFAULT_NONE_REASONING_MODELS = SetUtils.asSet(
            "gpt-5.2", "gpt-5.4", "gpt-5.4-mini", "gpt-5.4-nano");

    public OpenAiDelegateChatModel(Model delegate) {
        super(delegate);
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        return delegate.stream(messages, tools, adaptOptions(options));
    }

    /**
     * 按 OpenAI 官方端点的规则调整请求参数：去掉不被接受的 temperature；最大输出 Token 改用 max_completion_tokens
     *
     * 请求没有型号时（供应商连通测试），按客户端的默认型号判断
     */
    private GenerateOptions adaptOptions(GenerateOptions options) {
        if (options == null) {
            return null;
        }
        String model = StrUtil.blankToDefault(options.getModelName(), delegate.getModelName());
        boolean removeTemperature = options.getTemperature() != null
                && isTemperatureUnsupported(model, options.getReasoningEffort());
        if (!removeTemperature && options.getMaxTokens() == null) {
            return options;
        }
        GenerateOptions.Builder builder = copyOptions(options).maxTokens(null);
        if (removeTemperature) {
            builder.temperature(null);
        }
        if (options.getMaxCompletionTokens() == null) {
            builder.maxCompletionTokens(options.getMaxTokens());
        }
        return builder.build();
    }

    /**
     * 判断 OpenAI 官方型号在该推理强度下是否不接受 temperature
     *
     * 依据 OpenAI 官方文档：只有推理强度为 none 时支持 temperature；不支持 none 的型号全档不接受。
     * 型号标识可带日期快照后缀，例如 gpt-5-2025-08-07；未列出的型号保持原行为
     *
     * @param model 型号标识
     * @param reasoningEffort 请求的推理强度，null 表示使用型号默认值
     * @return 是否不接受 temperature
     */
    public static boolean isTemperatureUnsupported(String model, String reasoningEffort) {
        String baseModel = model == null ? null
                : SNAPSHOT_SUFFIX.matcher(model.trim().toLowerCase(Locale.ROOT)).replaceFirst("");
        if (baseModel == null) {
            return false;
        }
        if (TEMPERATURE_UNSUPPORTED_MODELS.contains(baseModel)) {
            return true;
        }
        if (DEFAULT_REASONING_MODELS.contains(baseModel)) {
            return !StrUtil.equalsIgnoreCase(REASONING_EFFORT_NONE, reasoningEffort);
        }
        if (DEFAULT_NONE_REASONING_MODELS.contains(baseModel)) {
            return reasoningEffort != null && !StrUtil.equalsIgnoreCase(REASONING_EFFORT_NONE, reasoningEffort);
        }
        return false;
    }

    /**
     * 判断 OpenAI 官方型号在未指定推理强度时是否会推理：全档不接受 temperature 的型号，及默认推理强度不为 none 的型号
     *
     * @param model 型号标识，可带日期快照后缀
     * @return 是否默认推理
     */
    public static boolean isDefaultReasoningModel(String model) {
        String baseModel = model == null ? null
                : SNAPSHOT_SUFFIX.matcher(model.trim().toLowerCase(Locale.ROOT)).replaceFirst("");
        return baseModel != null && (TEMPERATURE_UNSUPPORTED_MODELS.contains(baseModel)
                || DEFAULT_REASONING_MODELS.contains(baseModel));
    }

    /**
     * 判断 baseUrl 是否为 OpenAI 官方端点：主机为 api.openai.com 或其数据驻留子域名；为空时使用官方地址
     *
     * @param baseUrl 接口地址
     * @return 是否为官方端点
     */
    public static boolean isOfficialEndpoint(String baseUrl) {
        if (StrUtil.isBlank(baseUrl)) {
            return true;
        }
        try {
            String host = URI.create(baseUrl.trim()).getHost();
            return host != null && (OFFICIAL_HOST.equalsIgnoreCase(host)
                    || host.toLowerCase(Locale.ROOT).endsWith("." + OFFICIAL_HOST));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

}
