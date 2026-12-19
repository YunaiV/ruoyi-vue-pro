package cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.http.client.sse.ServerSentEventContext;
import dev.langchain4j.http.client.sse.ServerSentEventListener;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 通义（百炼 OpenAI 兼容模式）流式请求的超窗错误帧：HTTP 200 的流内错误帧带明确的超窗错误码时，以原错误帧构造 HttpException 回调失败
 *
 * LangChain4j 的 OpenAI 兼容客户端处理流内错误帧时丢掉错误码：data 里的 error 对象只留 message（InternalServerException），
 * event: error 帧只留原文（RuntimeException）且之后仍回调结束，业务识别不出「输入上下文超窗」。本类装饰它的监听器：
 * 1. 错误帧按 {@link AiChatUtils#isContextLengthExceeded} 的通义规则确认是超窗（error.code 或 DashScope 原生的根节点 code）时，
 *    不交给 LangChain4j，直接回调一次 onError（HTTP 状态码为实际的 200，消息为错误帧原文）；随后取消解析、释放读取，
 *    之后的事件、失败与关闭都不再转发
 * 2. 其它事件（正常输出、限流等其它错误帧）、HTTP 层的失败与关闭原样转发，仍由 LangChain4j 处理
 *
 * 只用于通义的对话模型，见 AiModelFactoryImpl#buildTongYiChatModel
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】OpenAI 兼容流式的流内错误帧（data 的 error 对象、event: error）以带错误码或原文的异常只回调一次 onError 后，删除本类及 AiModelFactoryImpl#buildTongYiChatModel 的监听器装饰 https://github.com/langchain4j/langchain4j/issues/6707
public class TongYiStreamErrorListener implements ServerSentEventListener {

    /**
     * 流内错误帧的 HTTP 状态码：响应已按 200 返回
     */
    private static final int HTTP_STATUS_OK = 200;

    private final ServerSentEventListener delegate;
    /**
     * 是否已按超窗回调失败
     */
    private final AtomicBoolean failed = new AtomicBoolean();

    public TongYiStreamErrorListener(ServerSentEventListener delegate) {
        this.delegate = delegate;
    }

    @Override
    public void onOpen(SuccessfulHttpResponse response) {
        delegate.onOpen(response);
    }

    @Override
    public void onEvent(ServerSentEvent event, ServerSentEventContext context) {
        if (!failed.get() && !failIfContextLengthExceeded(event, context)) {
            delegate.onEvent(event, context);
        }
    }

    @Override
    public void onEvent(ServerSentEvent event) {
        if (!failed.get() && !failIfContextLengthExceeded(event, null)) {
            delegate.onEvent(event);
        }
    }

    @Override
    public void onError(Throwable error) {
        if (!failed.get()) {
            delegate.onError(error);
        }
    }

    @Override
    public void onClose() {
        if (!failed.get()) {
            delegate.onClose();
        }
    }

    /**
     * 事件是超窗错误帧时回调一次失败，之后取消解析，释放旧流的读取（服务端可能不立即关闭连接）
     *
     * @param context 事件上下文，为空时无法取消（不带上下文的回调方式）
     * @return 是否已回调失败
     */
    private boolean failIfContextLengthExceeded(ServerSentEvent event, ServerSentEventContext context) {
        String data = event != null ? event.data() : null;
        // 先按错误码文本过滤，正常输出不逐帧解析
        if (!StrUtil.contains(data, AiChatUtils.CODE_CONTEXT_LENGTH_EXCEEDED)) {
            return false;
        }
        HttpException error = new HttpException(HTTP_STATUS_OK, data);
        if (!AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, error) || !failed.compareAndSet(false, true)) {
            return false;
        }
        try {
            delegate.onError(error);
        } finally {
            if (context != null) {
                context.parsingHandle().cancel();
            }
        }
        return true;
    }

}
