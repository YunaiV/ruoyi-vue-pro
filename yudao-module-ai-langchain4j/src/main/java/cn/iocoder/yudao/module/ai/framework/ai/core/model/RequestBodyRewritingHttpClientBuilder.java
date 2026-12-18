package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParser;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.function.UnaryOperator;

/**
 * 改写请求体的 {@link HttpClientBuilder} 装饰器：原生客户端只在构建时接受的协议字段，由本类在发出前补到请求体里
 *
 * 1. 超时等构建参数原样交给被装饰的 builder（未指定时取类路径上的默认实现），实际收发仍由它创建的 {@link HttpClient} 完成
 * 2. 只改写带请求体的请求（流式、同步两种 execute）；表单请求、无请求体的请求原样发出
 * 3. 改写规则在构建时固定，不随请求变化：需要按请求区分的值，由调用方按值路由到各自的客户端
 * 4. 可选的监听器装饰只作用于流式请求（execute 的回调方式），由调用方按协议提供，未提供时原样回调
 *
 * 异步（executeAsync）与 Flow 流式（stream）不经过本类：会话、同步调用都走 execute 的回调方式
 *
 * @author 芋道源码
 */
// TODO @AI：【等官方库】OpenAiResponsesDelegateStreamingChatModel、OpenAiResponsesTerminalGuardListener、OllamaThinkStreamingChatModel、TongYiStreamErrorListener 的 TODO 都完成、不再需要改写请求体与装饰监听器后，删除本类
public class RequestBodyRewritingHttpClientBuilder implements HttpClientBuilder {

    /**
     * 被装饰的 builder
     */
    private final HttpClientBuilder delegate;
    /**
     * 请求体的改写规则：入参为原请求体，返回发出的请求体；不需要改写时原样返回
     */
    private final UnaryOperator<String> bodyRewriter;
    /**
     * 流式请求的监听器装饰：例如补上流异常结束时的失败通知，为空时不装饰
     */
    private final UnaryOperator<ServerSentEventListener> listenerDecorator;

    public RequestBodyRewritingHttpClientBuilder(UnaryOperator<String> bodyRewriter) {
        this(HttpClientBuilderLoader.loadHttpClientBuilder(), bodyRewriter);
    }

    public RequestBodyRewritingHttpClientBuilder(HttpClientBuilder delegate, UnaryOperator<String> bodyRewriter) {
        this(delegate, bodyRewriter, null);
    }

    /**
     * @param delegate          被装饰的 builder
     * @param bodyRewriter      请求体的改写规则
     * @param listenerDecorator 流式请求的监听器装饰，为空时原样使用调用方的监听器
     */
    public RequestBodyRewritingHttpClientBuilder(HttpClientBuilder delegate, UnaryOperator<String> bodyRewriter,
                                                 UnaryOperator<ServerSentEventListener> listenerDecorator) {
        this.delegate = delegate;
        this.bodyRewriter = bodyRewriter;
        this.listenerDecorator = listenerDecorator;
    }

    @Override
    public Duration connectTimeout() {
        return delegate.connectTimeout();
    }

    @Override
    public HttpClientBuilder connectTimeout(Duration timeout) {
        delegate.connectTimeout(timeout);
        return this;
    }

    @Override
    public Duration readTimeout() {
        return delegate.readTimeout();
    }

    @Override
    public HttpClientBuilder readTimeout(Duration timeout) {
        delegate.readTimeout(timeout);
        return this;
    }

    @Override
    public HttpClient build() {
        return new RewritingHttpClient(delegate.build(), bodyRewriter, listenerDecorator);
    }

    /**
     * 发出前改写请求体的 {@link HttpClient}
     */
    private static class RewritingHttpClient implements HttpClient {

        private final HttpClient delegate;
        private final UnaryOperator<String> bodyRewriter;
        private final UnaryOperator<ServerSentEventListener> listenerDecorator;

        RewritingHttpClient(HttpClient delegate, UnaryOperator<String> bodyRewriter,
                            UnaryOperator<ServerSentEventListener> listenerDecorator) {
            this.delegate = delegate;
            this.bodyRewriter = bodyRewriter;
            this.listenerDecorator = listenerDecorator;
        }

        @Override
        public SuccessfulHttpResponse execute(HttpRequest request) {
            return delegate.execute(rewrite(request));
        }

        @Override
        public void execute(HttpRequest request, ServerSentEventParser parser, ServerSentEventListener listener) {
            delegate.execute(rewrite(request), parser, listenerDecorator != null ? listenerDecorator.apply(listener) : listener);
        }

        /**
         * 改写请求体：没有请求体、改写后不变时返回原请求；否则按原方法、地址（已含查询参数）、Header 重建
         */
        private HttpRequest rewrite(HttpRequest request) {
            if (request.body() == null) {
                return request;
            }
            String body = bodyRewriter.apply(request.body());
            if (body == null || body.equals(request.body())) {
                return request;
            }
            return HttpRequest.builder().method(request.method()).url(request.url())
                    .headers(new LinkedHashMap<>(request.headers())).body(body).build();
        }

    }

}
