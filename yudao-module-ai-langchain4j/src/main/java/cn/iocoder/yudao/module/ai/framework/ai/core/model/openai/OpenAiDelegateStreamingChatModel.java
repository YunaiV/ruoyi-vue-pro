package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.DelegatingStreamingChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * OpenAI 官方端点的 {@link StreamingChatModel} 委托实现
 *
 * 只补充两点，其余原样交给 {@link OpenAiStreamingChatModel}：
 * 1. 不接受 temperature 的型号及推理强度，发送前去掉 temperature，见 {@link #isTemperatureUnsupported(String, String)}
 * 2. 最大输出 Token 以 max_completion_tokens 发送：官方的推理型号不接受 max_tokens
 *
 * 厂商中转、Azure OpenAI 及其它复用 OpenAI 协议的平台不经过本类，保持原样
 *
 * 官方端点的对话已改走 Responses API（见 {@link OpenAiResponsesDelegateStreamingChatModel}），由它复用本类的型号规则与官方端点判断
 *
 * @author 芋道源码
 */
public class OpenAiDelegateStreamingChatModel extends DelegatingStreamingChatModel {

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

    /**
     * @param delegate 被复用的 {@link OpenAiStreamingChatModel}
     */
    public OpenAiDelegateStreamingChatModel(StreamingChatModel delegate) {
        super(delegate);
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        delegate.chat(adaptRequest(request), handler);
    }

    /**
     * 按 OpenAI 官方端点的规则调整请求参数：去掉不被接受的 temperature；最大输出 Token 改用 max_completion_tokens
     *
     * 请求没有型号时（供应商连通测试），按客户端的默认型号判断
     */
    private ChatRequest adaptRequest(ChatRequest request) {
        ChatRequestParameters parameters = request.parameters();
        String reasoningEffort = parameters instanceof OpenAiChatRequestParameters
                ? ((OpenAiChatRequestParameters) parameters).reasoningEffort() : null;
        ChatRequestParameters defaultParameters = delegate.defaultRequestParameters();
        String model = StrUtil.blankToDefault(parameters.modelName(),
                defaultParameters != null ? defaultParameters.modelName() : null);
        boolean removeTemperature = parameters.temperature() != null
                && isTemperatureUnsupported(model, reasoningEffort);
        if (!removeTemperature && parameters.maxOutputTokens() == null) {
            return request;
        }
        // 逐项复制：LangChain4j 的参数合并只会用非空值覆盖，不能把已有的值清空
        OpenAiChatRequestParameters.Builder builder = OpenAiChatRequestParameters.builder()
                .modelName(parameters.modelName()).topP(parameters.topP())
                .frequencyPenalty(parameters.frequencyPenalty()).presencePenalty(parameters.presencePenalty())
                .stopSequences(parameters.stopSequences()).toolSpecifications(parameters.toolSpecifications())
                .toolChoice(parameters.toolChoice()).responseFormat(parameters.responseFormat());
        if (!removeTemperature) {
            builder.temperature(parameters.temperature());
        }
        Integer maxCompletionTokens = parameters.maxOutputTokens();
        if (parameters instanceof OpenAiChatRequestParameters) {
            OpenAiChatRequestParameters openAiParameters = (OpenAiChatRequestParameters) parameters;
            builder.reasoningEffort(openAiParameters.reasoningEffort())
                    .parallelToolCalls(openAiParameters.parallelToolCalls())
                    .customParameters(openAiParameters.customParameters());
            if (openAiParameters.maxCompletionTokens() != null) {
                maxCompletionTokens = openAiParameters.maxCompletionTokens();
            }
        }
        builder.maxCompletionTokens(maxCompletionTokens);
        return ChatRequest.builder().messages(request.messages()).parameters(builder.build()).build();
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
        String baseModel = getBaseModel(model);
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
     * 判断 OpenAI 官方型号是否默认就会推理：未指定推理强度时也会推理，Responses 路由据此请求推理摘要
     *
     * 即全档不接受 temperature 的型号、默认推理强度不为 none 的型号；型号标识可带日期快照后缀
     *
     * @param model 型号标识
     * @return 是否默认推理
     */
    public static boolean isDefaultReasoningModel(String model) {
        String baseModel = getBaseModel(model);
        return baseModel != null && (TEMPERATURE_UNSUPPORTED_MODELS.contains(baseModel)
                || DEFAULT_REASONING_MODELS.contains(baseModel));
    }

    /**
     * 型号标识去掉首尾空白、转小写，并去掉日期快照后缀，例如 gpt-5-2025-08-07 转为 gpt-5
     *
     * @param model 型号标识
     * @return 基础型号标识；model 为 null 时返回 null
     */
    public static String getBaseModel(String model) {
        return model == null ? null : SNAPSHOT_SUFFIX.matcher(model.trim().toLowerCase(Locale.ROOT)).replaceFirst("");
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
