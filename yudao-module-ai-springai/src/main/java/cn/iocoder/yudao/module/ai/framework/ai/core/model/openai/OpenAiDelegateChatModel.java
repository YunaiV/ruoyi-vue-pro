package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 复用 {@link OpenAiChatModel} 的 {@link ChatModel} 实现类
 *
 * OpenAI 的厂商中转、Azure OpenAI，以及其它复用 OpenAiChatModel 的兼容平台（Grok 等，具体见 AiAutoConfiguration、AiModelFactoryImpl），
 * 都经过本类调用 {@link OpenAiChatModel}；AiModelFactoryImpl 创建的 OpenAI 官方端点改走 Responses API，见 {@link OpenAiResponsesDelegateChatModel}
 *
 * 只补充两点，工具调用、续调用回传思考内容、默认选项都原样交给 {@link OpenAiChatModel}：
 * 1. 流式思考内容的本次增量，见 {@link #stream(Prompt)}
 * 2. OpenAI 官方端点：不接受 temperature 的型号及推理强度，发送前去掉 temperature，见 {@link #isTemperatureUnsupported(String, String)}
 *
 * @author 芋道源码
 */
public class OpenAiDelegateChatModel implements ChatModel {

    /**
     * {@link OpenAiChatModel} 写入 AssistantMessage metadata 的思考内容 KEY；流式时为本次调用已收到的累计值
     */
    public static final String REASONING_CONTENT = "reasoningContent";
    /**
     * 流式时，本次 chunk 新增的思考内容 KEY，由 {@link #stream(Prompt)} 写入
     */
    public static final String REASONING_CONTENT_DELTA = "reasoningContentDelta";

    /**
     * OpenAI 官方端点的主机，含数据驻留端点（如 eu.api.openai.com）
     */
    private static final String OFFICIAL_HOST = "api.openai.com";

    /**
     * 思考强度：关闭思考
     */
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
     * 被复用的 {@link OpenAiChatModel}
     */
    private final ChatModel openAiChatModel;
    /**
     * 是否为 OpenAI 官方端点；只有官方端点按 {@link #isTemperatureUnsupported(String, String)} 去掉 temperature，
     * 厂商代理、Azure 及其它复用 OpenAiChatModel 的平台保持原样
     */
    private final boolean officialEndpoint;

    public OpenAiDelegateChatModel(ChatModel openAiChatModel) {
        this(openAiChatModel, false);
    }

    public OpenAiDelegateChatModel(ChatModel openAiChatModel, boolean officialEndpoint) {
        this.openAiChatModel = openAiChatModel;
        this.officialEndpoint = officialEndpoint;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return openAiChatModel.call(removeUnsupportedTemperature(prompt));
    }

    /**
     * 流式调用
     *
     * 特殊：Spring AI 2.x 的 {@link OpenAiChatModel} 流式时，把每个 chunk 的思考内容累加后写入 {@link #REASONING_CONTENT}，
     * 业务按 chunk 增量拼接会重复。这里按「本次累计 - 上次累计」计算增量，写入 {@link #REASONING_CONTENT_DELTA}，
     * 原累计值保持不变，供 ChatClient 工具调用聚合、续调用回传使用
     */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        // 每次调用（含 ChatClient 工具调用的每一轮）独立记录累计值，不放在实例字段，避免缓存的 ChatModel 被并发请求串用
        return Flux.defer(() -> {
            Map<String, String> lastReasoningContents = new HashMap<>();
            return openAiChatModel.stream(removeUnsupportedTemperature(prompt))
                    .map(response -> buildReasoningContentDelta(response, lastReasoningContents));
        });
    }

    /**
     * OpenAI 官方端点：型号及推理强度不接受 temperature 时，去掉请求选项里的 temperature
     *
     * 在发给 {@link OpenAiChatModel} 前处理，业务、ChatClient 默认选项回填的温度（如 0.7）也一并去掉；
     * 工具调用的续调用沿用同一份选项，无需重复处理
     */
    private Prompt removeUnsupportedTemperature(Prompt prompt) {
        if (!officialEndpoint || prompt == null || !(prompt.getOptions() instanceof OpenAiChatOptions)) {
            return prompt;
        }
        OpenAiChatOptions options = (OpenAiChatOptions) prompt.getOptions();
        if (options.getTemperature() == null
                || !isTemperatureUnsupported(options.getModel(), options.getReasoningEffort())) {
            return prompt;
        }
        return prompt.mutate().chatOptions(options.mutate().temperature(null).build()).build();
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
     * 判断 OpenAI 官方型号在未指定推理强度时是否默认推理：全档不接受 temperature 的型号、默认推理强度不为 none 的型号
     *
     * 型号标识可带日期快照后缀；未列出的型号按不推理处理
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
     * 判断 baseUrl 是否为 OpenAI 官方端点：主机为 api.openai.com 或其数据驻留子域名；为空时 SDK 使用官方地址
     *
     * @param baseUrl OpenAI 官方 SDK 的 baseUrl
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

    /**
     * 为 chunk 的每个 generation 写入思考内容的增量
     *
     * @param response              流式 chunk
     * @param lastReasoningContents 本次调用中，各 generation 上次的累计思考内容，KEY 与 {@link OpenAiChatModel} 一致为 id:index
     * @return 写入增量后的 chunk；没有思考内容时原样返回
     */
    static ChatResponse buildReasoningContentDelta(ChatResponse response, Map<String, String> lastReasoningContents) {
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            return response;
        }
        List<Generation> generations = new ArrayList<>(response.getResults().size());
        boolean changed = false;
        for (int i = 0; i < response.getResults().size(); i++) {
            Generation generation = response.getResults().get(i);
            AssistantMessage output = generation.getOutput();
            Object reasoningContent = output.getMetadata().get(REASONING_CONTENT);
            if (!(reasoningContent instanceof String)) {
                generations.add(generation);
                continue;
            }
            // 1. 计算增量：累计值以上次累计为前缀时取新增部分；否则（不应出现）整段作为增量，不丢内容
            String key = output.getMetadata().get("id") + ":" + ObjUtil.defaultIfNull(output.getMetadata().get("index"), i);
            String current = (String) reasoningContent;
            String last = lastReasoningContents.getOrDefault(key, "");
            String delta = current.startsWith(last) ? current.substring(last.length()) : current;
            lastReasoningContents.put(key, current);
            // 2. 写入增量，其余内容不变
            Map<String, Object> metadata = new HashMap<>(output.getMetadata());
            metadata.put(REASONING_CONTENT_DELTA, delta);
            generations.add(new Generation(output.mutate().properties(metadata).build(), generation.getMetadata()));
            changed = true;
        }
        return changed ? ChatResponse.builder().from(response).generations(generations).build() : response;
    }

    @Override
    public ChatOptions getOptions() {
        return openAiChatModel.getOptions();
    }

}
