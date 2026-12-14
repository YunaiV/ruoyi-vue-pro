package cn.iocoder.yudao.module.ai1.framework.ai.core.model.xinghuo;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.DelegatingChatModel;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import reactor.core.publisher.Flux;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel.CHAT_COMPLETIONS_PATH;
import static cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleChatModel.buildChatModel;

/**
 * 讯飞星火的对话模型：X2 与 X2 Flash 的接口地址不同、请求型号相同，按每次请求的型号选择地址
 *
 * 1. 两个地址都兼容 OpenAI 协议，各持有一个 AgentScope 的 OpenAIChatModel，随本实例复用
 * 2. 实际传给厂商的型号统一为 spark-x；请求没有型号时（供应商连通测试）使用默认型号 X2 Flash
 * 3. 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class XingHuoChatModel extends DelegatingChatModel {

    /**
     * 星火 X2
     *
     * @see <a href="https://spark-api-open.xf-yun.com/x2/chat/completions">接口地址</a>
     */
    public static final String MODEL_X2 = "x2";
    /**
     * 星火 X2 Flash
     *
     * @see <a href="https://spark-api-open.xf-yun.com/agent/v1/chat/completions">接口地址</a>
     */
    public static final String MODEL_X2_FLASH = "x2-flash";
    /**
     * 默认型号：请求没有型号时使用
     */
    public static final String MODEL_DEFAULT = MODEL_X2_FLASH;

    public static final String BASE_URL_X2 = "https://spark-api-open.xf-yun.com/x2";
    public static final String BASE_URL_X2_FLASH = "https://spark-api-open.xf-yun.com/agent/v1";

    /**
     * 实际传给厂商的型号
     */
    private static final String API_MODEL = "spark-x";

    /**
     * 星火 X2 的原生客户端；X2 Flash 的原生客户端为 {@link #delegate}
     */
    private final Model modelX2;

    /**
     * @param apiKey API 密钥
     */
    public XingHuoChatModel(String apiKey) {
        super(buildChatModel(apiKey, BASE_URL_X2_FLASH, CHAT_COMPLETIONS_PATH, null, API_MODEL, Collections.emptyMap()));
        this.modelX2 = buildChatModel(apiKey, BASE_URL_X2, CHAT_COMPLETIONS_PATH, null, API_MODEL, Collections.emptyMap());
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        // 1. 按业务型号选择接口地址：没有型号或 X2 Flash 走 X2 Flash，其余走 X2
        String model = options != null ? options.getModelName() : null;
        Model chatModel = model == null || MODEL_X2_FLASH.equalsIgnoreCase(model) ? delegate : modelX2;
        // 2. 型号统一替换为 spark-x
        GenerateOptions apiModel = GenerateOptions.builder().modelName(API_MODEL).build();
        return chatModel.stream(messages, tools, GenerateOptions.mergeOptions(apiModel, options));
    }

    @Override
    public String getModelName() {
        return API_MODEL;
    }

}
