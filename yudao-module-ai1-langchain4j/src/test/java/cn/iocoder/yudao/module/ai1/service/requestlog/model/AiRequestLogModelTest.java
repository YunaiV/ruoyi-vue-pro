package cn.iocoder.yudao.module.ai1.service.requestlog.model;

import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.DefaultChatRequestParameters;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.chat.response.StreamingHandle;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * {@link AiRequestLogModel} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiRequestLogModelTest {

    private static final ChatRequest REQUEST = ChatRequest.builder().messages(UserMessage.from("你好")).build();

    private final CapturingModel delegate = new CapturingModel();
    private final AiRequestLogService requestLogService = mock(AiRequestLogService.class);
    private final AiRequestLogCreateReqDTO createReqDTO = new AiRequestLogCreateReqDTO();

    @Test
    public void testDelegateModelMetadata() {
        // 准备参数：被包装的模型带默认型号、供应商与能力
        StreamingChatModel delegate = new StreamingChatModel() {

            @Override
            public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            }

            @Override
            public ChatRequestParameters defaultRequestParameters() {
                return DefaultChatRequestParameters.builder().modelName("gpt-5-mini").build();
            }

            @Override
            public ModelProvider provider() {
                return ModelProvider.OPEN_AI;
            }

            @Override
            public Set<Capability> supportedCapabilities() {
                return Collections.singleton(Capability.RESPONSE_FORMAT_JSON_SCHEMA);
            }

        };

        // 调用
        AiRequestLogModel model = new AiRequestLogModel(delegate, mock(AiRequestLogService.class),
                new AiRequestLogCreateReqDTO());
        // 断言：默认请求参数、供应商、能力取被包装的模型，不退回接口的默认值
        assertEquals("gpt-5-mini", model.defaultRequestParameters().modelName());
        assertEquals(ModelProvider.OPEN_AI, model.provider());
        assertEquals(Collections.singleton(Capability.RESPONSE_FORMAT_JSON_SCHEMA), model.supportedCapabilities());
    }

    @Test
    public void testChat_roundKey() {
        // 准备参数
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        RecordingHandler handler1 = new RecordingHandler();
        RecordingHandler handler2 = new RecordingHandler();
        PartialResponseContext context = new PartialResponseContext(mock(StreamingHandle.class));
        ChatResponse response1 = buildResponse("你好", 10);
        ChatResponse response2 = buildResponse("再见", 20);

        // 调用：第一轮返回分块后，第二轮先完成，第一轮的完整响应迟到
        model.chat(REQUEST, handler1);
        delegate.handlers.get(0).onPartialResponse(new PartialResponse("你"), context);
        delegate.handlers.get(0).onPartialResponse(new PartialResponse("好"), context);
        model.chat(REQUEST, handler2);
        delegate.handlers.get(1).onCompleteResponse(response2);
        delegate.handlers.get(0).onCompleteResponse(response1);
        // 断言：分块与完整响应原样交给各自的下游
        assertEquals(Arrays.asList("你", "好"), handler1.partials);
        assertSame(context, handler1.contexts.get(0));
        assertEquals(Collections.singletonList(response1), handler1.responses);
        assertEquals(Collections.singletonList(response2), handler2.responses);
        // 断言：分块不统计，完整响应按发起时的轮次键统计，两轮不混用
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:2"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(response2), eq("round:2"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(response1), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testChat_cancelAndClose() {
        // 准备参数
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        RecordingHandler handler = new RecordingHandler();
        StreamingHandle streamingHandle = mock(StreamingHandle.class);
        ChatResponse response = buildResponse("你好", 10);

        // 调用：下游通过分块上下文取消，调用方关闭后，完整响应迟到
        model.chat(REQUEST, handler);
        delegate.handlers.get(0).onPartialResponse(new PartialResponse("你"), new PartialResponseContext(streamingHandle));
        handler.contexts.get(0).streamingHandle().cancel();
        model.close();
        delegate.handlers.get(0).onCompleteResponse(response);
        // 断言：取消到达原生客户端；迟到的响应仍交给下游，但不再统计
        verify(streamingHandle).cancel();
        assertEquals(Collections.singletonList(response), handler.responses);
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testChat_error() {
        // 准备参数
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        RecordingHandler handler = new RecordingHandler();
        RuntimeException exception = new IllegalStateException("模型调用失败");

        // 调用
        model.chat(REQUEST, handler);
        delegate.handlers.get(0).onPartialResponse(new PartialResponse("你"),
                new PartialResponseContext(mock(StreamingHandle.class)));
        delegate.handlers.get(0).onError(exception);
        // 断言：失败原样交给下游，只有轮次登记，没有用量统计
        assertEquals(Collections.singletonList("你"), handler.partials);
        assertEquals(Collections.singletonList(exception), handler.errors);
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testChat_collectFailure() {
        // 准备参数
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        RecordingHandler handler = new RecordingHandler();
        ChatResponse response = buildResponse("你好", 10);
        // mock 方法：采集失败
        doThrow(new IllegalStateException("采集失败")).when(requestLogService).setCreateReqDTO(any(), any(), any());

        // 调用
        model.chat(REQUEST, handler);
        delegate.handlers.get(0).onCompleteResponse(response);
        // 断言：完整响应仍交给下游
        assertEquals(Collections.singletonList(response), handler.responses);
        assertEquals(Collections.emptyList(), handler.errors);
    }

    private static ChatResponse buildResponse(String text, int outputTokens) {
        return ChatResponse.builder().aiMessage(AiMessage.from(text))
                .tokenUsage(new TokenUsage(100, outputTokens)).build();
    }

    /**
     * 原生模型替身：记录每一轮收到的回调，由测试按需触发
     */
    private static class CapturingModel implements StreamingChatModel {

        private final List<StreamingChatResponseHandler> handlers = new ArrayList<>();

        @Override
        public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            handlers.add(handler);
        }

    }

    /**
     * 下游回调：记录收到的分块、完整响应与失败
     */
    private static class RecordingHandler implements StreamingChatResponseHandler {

        private final List<String> partials = new ArrayList<>();
        private final List<PartialResponseContext> contexts = new ArrayList<>();
        private final List<ChatResponse> responses = new ArrayList<>();
        private final List<Throwable> errors = new ArrayList<>();

        @Override
        public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context) {
            partials.add(partialResponse.text());
            contexts.add(context);
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            responses.add(completeResponse);
        }

        @Override
        public void onError(Throwable error) {
            errors.add(error);
        }

    }

}
