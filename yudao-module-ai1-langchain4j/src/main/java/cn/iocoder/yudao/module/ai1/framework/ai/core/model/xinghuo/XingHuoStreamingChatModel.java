package cn.iocoder.yudao.module.ai1.framework.ai.core.model.xinghuo;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.DelegatingStreamingChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.DefaultChatRequestParameters;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;

import java.util.Collections;

import static cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel.buildChatModel;

/**
 * 讯飞星火 {@link StreamingChatModel} 实现类
 *
 * 1. 星火 X2、X2 Flash 按接口地址区分，实际传给厂商的型号统一为 spark-x；两个地址都兼容 OpenAI 协议
 * 2. 各持有一个 LangChain4j 的 OpenAiStreamingChatModel，随本实例复用；X2 Flash 的客户端为 {@link #delegate}
 * 3. 请求没有型号时（供应商连通测试）使用默认型号 X2 Flash
 * 4. 与 Spring AI 制品一致，固定使用官方地址，不采用供应商填写的地址
 *
 * @author 芋道源码
 */
public class XingHuoStreamingChatModel extends DelegatingStreamingChatModel {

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
     * 默认型号：请求没有型号时使用，与 Spring AI 制品一致
     */
    public static final String MODEL_DEFAULT = MODEL_X2_FLASH;

    public static final String BASE_URL_X2 = "https://spark-api-open.xf-yun.com/x2";
    public static final String BASE_URL_X2_FLASH = "https://spark-api-open.xf-yun.com/agent/v1";

    /**
     * 实际传给厂商的型号
     */
    private static final String API_MODEL = "spark-x";

    /**
     * 星火 X2 的模型
     */
    private final StreamingChatModel chatModelX2;

    /**
     * @param apiKey API 密钥
     */
    public XingHuoStreamingChatModel(String apiKey) {
        this(buildChatModel(BASE_URL_X2, apiKey, Collections.emptyMap(), true, API_MODEL),
                buildChatModel(BASE_URL_X2_FLASH, apiKey, Collections.emptyMap(), true, API_MODEL));
    }

    public XingHuoStreamingChatModel(StreamingChatModel chatModelX2, StreamingChatModel chatModelX2Flash) {
        super(chatModelX2Flash);
        this.chatModelX2 = chatModelX2;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        // 1. 按业务型号选择接口地址：没有型号或 X2 Flash 走 X2 Flash，其余走 X2
        String model = request.parameters().modelName();
        StreamingChatModel chatModel = model == null || MODEL_X2_FLASH.equals(model) ? delegate : chatModelX2;
        // 2. 型号统一替换为 spark-x
        ChatRequest apiRequest = ChatRequest.builder().messages(request.messages())
                .parameters(request.parameters().overrideWith(
                        DefaultChatRequestParameters.builder().modelName(API_MODEL).build()))
                .build();
        chatModel.chat(apiRequest, handler);
    }

}
