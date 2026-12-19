package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableSet;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.http.client.sse.ServerSentEventContext;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParsingHandle;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * OpenAI Responses 流式请求的终态保护：流关闭时还没有收到结束或失败的终态，补一次失败通知
 *
 * LangChain4j 的 Responses 客户端按 data 的 type 处理终态（不看 event 名）：response.completed、response.incomplete 回调结束，
 * response.failed、response.error 回调失败；顶层 error 事件不处理，onClose 也不处理。连接被中转截断、服务端未发终态就结束流时，
 * 调用方会一直等待。本类装饰它的监听器：
 * 1. 与 LangChain4j 一致按 data 的 type 识别终态，且只在它处理完该事件之后标记：event 名与 data 不符、空 data、截断的 JSON 都不算终态
 * 2. 顶层 error 事件：转为一次失败通知
 * 3. 已到终态、或 HTTP 层已回调 onError 后，不再通知失败；流关闭时仍未结束、且调用方没有取消：回调一次 onError，再原样回调 onClose
 * 4. 其余回调原样转发，事件内容不做修改
 *
 * 只用于 Responses 的原生客户端，见 {@link OpenAiResponsesDelegateStreamingChatModel#buildClient}；其它协议不经过本类
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】Responses 流式在终态事件之前关闭时回调 onError 后，删除本类及 OpenAiResponsesDelegateStreamingChatModel#buildClient 的监听器装饰 https://github.com/langchain4j/langchain4j/issues/6705
public class OpenAiResponsesTerminalGuardListener implements ServerSentEventListener {

    /**
     * 终态事件的 type：LangChain4j 收到后回调结束或失败
     */
    private static final Set<String> TERMINAL_TYPES = ImmutableSet.of("response.completed", "response.incomplete",
            "response.failed", "response.error");
    /**
     * 顶层错误事件的 type：LangChain4j 不处理，由本类转为失败通知
     */
    private static final String ERROR_TYPE = "error";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ServerSentEventListener delegate;
    /**
     * 是否已到终态：LangChain4j 已处理终态事件，或已回调失败
     */
    private final AtomicBoolean terminated = new AtomicBoolean();
    /**
     * 解析句柄：调用方取消后，不再补失败通知
     */
    private volatile ServerSentEventParsingHandle parsingHandle;

    public OpenAiResponsesTerminalGuardListener(ServerSentEventListener delegate) {
        this.delegate = delegate;
    }

    @Override
    public void onOpen(SuccessfulHttpResponse response) {
        delegate.onOpen(response);
    }

    @Override
    public void onEvent(ServerSentEvent event, ServerSentEventContext context) {
        if (context != null) {
            parsingHandle = context.parsingHandle();
        }
        delegate.onEvent(event, context);
        afterEvent(event);
    }

    @Override
    public void onEvent(ServerSentEvent event) {
        delegate.onEvent(event);
        afterEvent(event);
    }

    @Override
    public void onError(Throwable error) {
        // 已到终态（例如已回调失败）时不重复通知
        if (terminated.compareAndSet(false, true)) {
            delegate.onError(error);
        }
    }

    @Override
    public void onClose() {
        if (!isCancelled() && terminated.compareAndSet(false, true)) {
            delegate.onError(new IllegalStateException("OpenAI Responses 流式响应在收到结束事件之前已关闭"));
        }
        delegate.onClose();
    }

    /**
     * LangChain4j 处理完事件之后：终态事件标记已结束；顶层 error 事件补一次失败通知。处理时抛出异常（如截断的 JSON）不会走到这里
     */
    private void afterEvent(ServerSentEvent event) {
        String type = getType(event);
        if (TERMINAL_TYPES.contains(type)) {
            terminated.set(true);
        } else if (ERROR_TYPE.equals(type) && !isCancelled() && terminated.compareAndSet(false, true)) {
            delegate.onError(new IllegalStateException("OpenAI Responses 流式响应返回错误：" + getErrorMessage(event)));
        }
    }

    private boolean isCancelled() {
        ServerSentEventParsingHandle handle = parsingHandle;
        return handle != null && handle.isCancelled();
    }

    /**
     * 事件 data 的 type：与 LangChain4j 一致，只解析 JSON 对象；空 data、解析失败时为 null
     */
    static String getType(ServerSentEvent event) {
        JsonNode node = parseData(event);
        return node != null && node.path("type").isTextual() ? node.path("type").asText() : null;
    }

    /**
     * 顶层 error 事件的错误信息：message 在顶层或 error 对象里；都没有时为原始 data
     */
    private static String getErrorMessage(ServerSentEvent event) {
        JsonNode node = parseData(event);
        if (node == null) {
            return event.data();
        }
        JsonNode message = node.path("message").isTextual() ? node.path("message") : node.path("error").path("message");
        return message.isTextual() && StrUtil.isNotBlank(message.asText()) ? message.asText() : event.data();
    }

    private static JsonNode parseData(ServerSentEvent event) {
        String data = event != null ? event.data() : null;
        if (StrUtil.isBlank(data) || !data.trim().startsWith("{")) {
            return null;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(data);
            return node != null && node.isObject() ? node : null;
        } catch (Exception ex) {
            return null;
        }
    }

}
