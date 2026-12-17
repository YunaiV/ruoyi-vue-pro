package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowLlmNodeHandler} 的单元测试：最大 Token 数取节点配置与模型输出上限的较小值，小于等于 0 的取值按没有配置处理
 *
 * @author 芋道源码
 */
public class AiWorkflowLlmNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowLlmNodeHandler handler;

    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;

    @Test
    public void testExecute_maxTokensWithinModelLimit() {
        // 准备参数：节点配置的最大 Token 数小于模型的输出上限（256）
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"maxTokens\":64}");
        // mock 方法
        RecordingModel chatModel = mockChatModel(chatModelDO());

        // 调用
        Map<String, Object> outputs = handler.execute(context, handler.buildInputs(context)).getOutputs();
        // 断言：取节点配置
        assertEquals("ok", outputs.get("text"));
        assertEquals(Collections.singletonList(64), chatModel.maxTokens);
    }

    @Test
    public void testExecute_maxTokensExceedModelLimit() {
        // 准备参数：节点配置的最大 Token 数超过模型的输出上限（256）
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"maxTokens\":4096}");
        // mock 方法
        RecordingModel chatModel = mockChatModel(chatModelDO());

        // 调用
        handler.execute(context, handler.buildInputs(context));
        // 断言：取模型上限
        assertEquals(Collections.singletonList(256), chatModel.maxTokens);
    }

    @Test
    public void testExecute_maxTokensNotPositive() {
        // 准备参数：绕过校验的节点配置为 0
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"maxTokens\":0}");
        // mock 方法：历史数据里模型的输出上限为 0
        RecordingModel chatModel = mockChatModel(chatModelDO().setMaxOutputTokens(0));

        // 调用
        handler.execute(context, handler.buildInputs(context));
        // 断言：都按没有配置处理，不下发 0
        assertEquals(1, chatModel.maxTokens.size());
        assertNull(chatModel.maxTokens.get(0));
    }

    /**
     * 给定模型可用，回复「ok」
     */
    private RecordingModel mockChatModel(AiModelDO model) {
        when(modelService.validateModel(3L)).thenReturn(model);
        RecordingModel chatModel = new RecordingModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        return chatModel;
    }

    private static AiModelDO chatModelDO() {
        return AiModelDO.builder().id(3L).type(AiModelTypeEnum.CHAT.getType()).platform("OPENAI").model("gpt-4o-mini")
                .temperature(0.7).maxOutputTokens(256).build();
    }

    private static AiWorkflowNodeContext context(String config) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("llm_1", "llm", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, 1L, node, Collections.emptyMap());
    }

    /**
     * 记录每次请求最大 Token 数的假模型：回复「ok」
     */
    private static class RecordingModel implements Model {

        private final List<Integer> maxTokens = new ArrayList<>();

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                maxTokens.add(options != null ? options.getMaxTokens() : null);
                return Flux.just(ChatResponse.builder().content(Collections.<ContentBlock>singletonList(
                        TextBlock.builder().text("ok").build())).build());
            });
        }

        @Override
        public String getModelName() {
            return "gpt-4o-mini";
        }

    }

}
