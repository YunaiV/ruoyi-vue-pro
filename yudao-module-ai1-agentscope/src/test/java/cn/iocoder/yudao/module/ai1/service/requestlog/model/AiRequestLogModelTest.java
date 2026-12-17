package cn.iocoder.yudao.module.ai1.service.requestlog.model;

import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiRequestLogModel} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiRequestLogModelTest {

    private final Model delegate = mock(Model.class);
    private final AiRequestLogService requestLogService = mock(AiRequestLogService.class);
    private final AiRequestLogCreateReqDTO createReqDTO = new AiRequestLogCreateReqDTO();

    @Test
    public void testStream_roundKey() {
        // mock 方法：第一轮两个分块（最后一个带用量），第二轮一个分块
        ChatResponse chunk11 = buildChunk("你", null);
        ChatResponse chunk12 = buildChunk("好", 10);
        ChatResponse chunk21 = buildChunk("再见", 20);
        when(delegate.stream(any(), any(), any())).thenReturn(Flux.just(chunk11, chunk12), Flux.just(chunk21));
        List<ChatResponse> listened = new ArrayList<>();
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO, listened::add);

        // 调用
        List<ChatResponse> round1 = stream(model).collectList().block();
        List<ChatResponse> round2 = stream(model).collectList().block();
        // 断言：业务响应原样交给下游与监听
        assertEquals(Arrays.asList(chunk11, chunk12), round1);
        assertEquals(Collections.singletonList(chunk21), round2);
        assertEquals(Arrays.asList(chunk11, chunk12, chunk21), listened);
        assertEquals(2, model.getRoundCount());
        // 断言：同一轮的分块共用轮次键，第二轮换新键
        InOrder inOrder = inOrder(requestLogService);
        inOrder.verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        inOrder.verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk11), eq("round:1"));
        inOrder.verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk12), eq("round:1"));
        inOrder.verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:2"));
        inOrder.verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk21), eq("round:2"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testStream_close() {
        // mock 方法：分块由测试逐个推送
        Sinks.Many<ChatResponse> sink = Sinks.many().unicast().onBackpressureBuffer();
        when(delegate.stream(any(), any(), any())).thenReturn(sink.asFlux());
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        List<ChatResponse> received = new ArrayList<>();
        ChatResponse chunk1 = buildChunk("你", null);
        ChatResponse chunk2 = buildChunk("好", 10);

        // 调用：关闭后上游仍返回分块
        stream(model).subscribe(received::add);
        sink.tryEmitNext(chunk1);
        model.close();
        sink.tryEmitNext(chunk2);
        sink.tryEmitComplete();
        // 断言：迟到的分块仍交给下游，但不再统计
        assertEquals(Arrays.asList(chunk1, chunk2), received);
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk1), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testStream_cancel() {
        // mock 方法：分块由测试逐个推送
        Sinks.Many<ChatResponse> sink = Sinks.many().unicast().onBackpressureBuffer();
        when(delegate.stream(any(), any(), any())).thenReturn(sink.asFlux());
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        List<ChatResponse> received = new ArrayList<>();
        ChatResponse chunk1 = buildChunk("你", null);
        ChatResponse chunk2 = buildChunk("好", 10);

        // 调用：下游取消订阅后，上游再推送分块
        Disposable disposable = stream(model).subscribe(received::add);
        sink.tryEmitNext(chunk1);
        disposable.dispose();
        sink.tryEmitNext(chunk2);
        // 断言：取消后的分块既不交给下游，也不统计
        assertEquals(Collections.singletonList(chunk1), received);
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk1), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testStream_error() {
        // mock 方法：返回一个分块后失败
        ChatResponse chunk = buildChunk("你", null);
        RuntimeException exception = new IllegalStateException("模型调用失败");
        when(delegate.stream(any(), any(), any())).thenReturn(Flux.just(chunk).concatWith(Flux.error(exception)));
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO);
        List<ChatResponse> received = new ArrayList<>();
        AtomicReference<Throwable> error = new AtomicReference<>();

        // 调用
        stream(model).subscribe(received::add, error::set);
        // 断言：失败原样交给下游，失败前的分块已统计
        assertEquals(Collections.singletonList(chunk), received);
        assertSame(exception, error.get());
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), isNull(), eq("round:1"));
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk), eq("round:1"));
        verifyNoMoreInteractions(requestLogService);
    }

    @Test
    public void testStream_listenerStop() {
        // mock 方法：上游有两个分块，监听在第一个分块上停止生成
        ChatResponse chunk1 = buildChunk("你", null);
        ChatResponse chunk2 = buildChunk("好", 10);
        when(delegate.stream(any(), any(), any())).thenReturn(Flux.just(chunk1, chunk2));
        RuntimeException stop = new IllegalStateException("停止生成");
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO, response -> {
            throw stop;
        });
        List<ChatResponse> received = new ArrayList<>();
        AtomicReference<Throwable> error = new AtomicReference<>();

        // 调用
        stream(model).subscribe(received::add, error::set);
        // 断言：本轮终止，第一个分块先统计，第二个分块不再统计
        assertEquals(Collections.emptyList(), received);
        assertSame(stop, error.get());
        verify(requestLogService).setCreateReqDTO(same(createReqDTO), same(chunk1), eq("round:1"));
        verify(requestLogService, never()).setCreateReqDTO(any(), same(chunk2), any());
    }

    @Test
    public void testStream_collectFailure() {
        // mock 方法：采集失败
        ChatResponse chunk = buildChunk("你好", 10);
        when(delegate.stream(any(), any(), any())).thenReturn(Flux.just(chunk));
        doThrow(new IllegalStateException("采集失败")).when(requestLogService).setCreateReqDTO(any(), any(), any());
        List<ChatResponse> listened = new ArrayList<>();
        AiRequestLogModel model = new AiRequestLogModel(delegate, requestLogService, createReqDTO, listened::add);

        // 调用
        List<ChatResponse> received = stream(model).collectList().block();
        // 断言：业务响应仍交给下游与监听
        assertEquals(Collections.singletonList(chunk), received);
        assertEquals(Collections.singletonList(chunk), listened);
    }

    private static Flux<ChatResponse> stream(AiRequestLogModel model) {
        return model.stream(Collections.emptyList(), Collections.emptyList(), null);
    }

    private static ChatResponse buildChunk(String text, Integer outputTokens) {
        ChatResponse.Builder builder = ChatResponse.builder()
                .content(Collections.singletonList(TextBlock.builder().text(text).build()));
        if (outputTokens != null) {
            builder.usage(ChatUsage.builder().inputTokens(100).outputTokens(outputTokens).build());
        }
        return builder.build();
    }

}
