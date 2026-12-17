package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ClassLoaderUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiA2aTypeEnum;
import cn.iocoder.yudao.module.ai1.util.AiA2aUtils;
import com.google.common.collect.ImmutableList;
import io.agentscope.core.a2a.agent.A2aAgent;
import io.agentscope.core.a2a.agent.A2aAgentConfig;
import io.agentscope.core.a2a.agent.card.AgentCardResolver;
import io.agentscope.core.a2a.agent.card.WellKnownAgentCardResolver;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.AgentResultEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import lombok.extern.slf4j.Slf4j;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransport;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransportConfigBuilder;
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext;
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallInterceptor;
import org.a2aproject.sdk.client.transport.spi.interceptors.PayloadAndHeaders;
import org.a2aproject.sdk.spec.AgentCard;

import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_CALL_FAIL;

/**
 * 远端 A2A 智能体的客户端：基于 AgentScope 的 A2aAgent（A2A 协议 1.0，JSON-RPC 绑定）
 *
 * 只做客户端：读取 Agent Card → 发送一条用户消息 → 把远端的回复折算成正文增量。每次调用新建 A2aAgent，不保留它的会话记忆，
 * 上下文由远端按 contextId 维护
 *
 * @author 芋道源码
 */
@Slf4j
public class AiA2aClient {

    /**
     * 等待远端事件的最长间隔
     */
    private static final Duration TIMEOUT = Duration.ofMinutes(10);
    /**
     * A2aAgent 对「流式任务以失败、取消等终态结束」的表示：不抛异常，而是把这段文字作为结果返回，这里按前缀识别为调用失败
     */
    private static final String TASK_FAILED_PREFIX = "A2A task ended with state: ";
    private static final String TASK_FAILED_MESSAGE_SEPARATOR = ", message: ";
    /**
     * Nacos 的 Agent Card 解析器类名：按需引入 agentscope-extensions-nacos-a2a 后才能使用 Nacos 注册中心
     */
    private static final String NACOS_RESOLVER_CLASS = "io.agentscope.core.nacos.a2a.discovery.NacosAgentCardResolver";

    /**
     * 向远端 A2A 智能体发送一条用户消息，阻塞到回复结束
     *
     * @param config        连接配置
     * @param contextId     A2A contextId，同一个会话保持不变
     * @param text          用户消息的文本
     * @param deltaConsumer 正文增量的消费者，在调用线程执行
     * @param activeChecker 本次生成是否仍在进行的检查，已停止时抛出异常
     * @return 完整的回复正文
     */
    public static String send(AiAgentDO.A2aConfig config, String contextId, String text,
                              Consumer<String> deltaConsumer, Runnable activeChecker) {
        AgentCardResolver cardResolver = null;
        try {
            // 1. 构建 A2aAgent：读取 Agent Card 发生在调用时
            cardResolver = buildCardResolver(config);
            A2aAgent.Builder builder = A2aAgent.builder().name(config.getAgentName()).agentCardResolver(cardResolver);
            // 鉴权请求头：A2aAgent 只在读取 Agent Card 时带上，发送消息要靠拦截器补上；Nacos 注册中心没有这一项
            Map<String, String> headers = AiA2aTypeEnum.isNacos(config.getType()) ? Collections.emptyMap()
                    : MapUtil.emptyIfNull(config.getAuthHeaders());
            if (!headers.isEmpty()) {
                builder.a2aAgentConfig(A2aAgentConfig.builder().withTransport(JSONRPCTransport.class,
                        new JSONRPCTransportConfigBuilder().addInterceptor(new HeaderInterceptor(headers)).build()).build());
            }
            A2aAgent agent = builder.build();

            // 2. 发送消息：contextId 经运行上下文的会话编号传给远端；事件在调用线程消费，便于响应停止。
            // 停止生成时线程被中断，订阅随之取消，A2aAgent 会通知远端取消任务
            Msg message = Msg.builder().role(MsgRole.USER).name("user")
                    .content(ImmutableList.of(TextBlock.builder().text(text).build())).build();
            RuntimeContext runtimeContext = RuntimeContext.builder().sessionId(contextId).build();
            StringBuilder reply = new StringBuilder();
            for (AgentEvent event : agent.streamEvents(ImmutableList.of(message), runtimeContext).timeout(TIMEOUT).toIterable()) {
                activeChecker.run();
                // 情况一：正文增量（产物分块、执行中的状态消息）
                if (event instanceof TextBlockDeltaEvent) {
                    TextBlockDeltaEvent deltaEvent = (TextBlockDeltaEvent) event;
                    append(reply, deltaEvent.getDelta(), deltaConsumer);
                    continue;
                }
                // 情况二：最终结果
                if (event instanceof AgentResultEvent && ((AgentResultEvent) event).getResult() != null) {
                    AgentResultEvent resultEvent = (AgentResultEvent) event;
                    String result = resultEvent.getResult().getTextContent();
                    // 远端任务失败：已下发的内容保留，本次调用按失败处理
                    if (StrUtil.startWith(result, TASK_FAILED_PREFIX)) {
                        throw exception(AGENT_A2A_CALL_FAIL, StrUtil.contains(result, TASK_FAILED_MESSAGE_SEPARATOR)
                                ? StrUtil.subAfter(result, TASK_FAILED_MESSAGE_SEPARATOR, false)
                                : "远端任务状态为 " + StrUtil.removePrefix(result, TASK_FAILED_PREFIX));
                    }
                    // 没有下发过增量（例如远端不支持流式）时，结果的正文就是回复
                    if (reply.length() == 0) {
                        append(reply, result, deltaConsumer);
                    }
                }
            }
            if (reply.length() == 0) {
                throw exception(AGENT_A2A_CALL_FAIL, "远端没有返回文本内容");
            }
            return reply.toString();
        } catch (ServiceException | CancellationException e) {
            throw e;
        } catch (Exception e) {
            // 停止生成时线程被中断，异常类型不确定：先由存活检查抛出停止，其余按调用失败处理
            activeChecker.run();
            log.warn("[send][远端 A2A 智能体({}) 调用失败]", config.getAgentName(), e);
            throw exception(AGENT_A2A_CALL_FAIL, getErrorMessage(e));
        } finally {
            // Nacos 的解析器持有客户端连接，用完关闭
            if (cardResolver instanceof AutoCloseable) {
                AutoCloseable closeable = (AutoCloseable) cardResolver;
                try {
                    closeable.close();
                } catch (Exception e) {
                    log.warn("[send][Agent Card 解析器关闭失败]", e);
                }
            }
        }
    }

    /**
     * 构建 Agent Card 解析器：Nacos 注册中心，或 Well-Known 地址
     */
    private static AgentCardResolver buildCardResolver(AiAgentDO.A2aConfig config) throws Exception {
        // 情况一：Nacos 注册中心
        if (AiA2aTypeEnum.isNacos(config.getType())) {
            if (!ClassLoaderUtil.isPresent(NACOS_RESOLVER_CLASS)) {
                throw exception(AGENT_A2A_CALL_FAIL, "未引入 agentscope-extensions-nacos-a2a 依赖，不能使用 Nacos 注册中心");
            }
            return AiA2aNacosCardResolver.buildCardResolver(config);
        }
        // 情况二：Well-Known 地址。SDK 会用路径覆盖服务地址里的路径，这里先拼成完整地址，再拆成「源 + 路径」传入
        URI cardUri = AiA2aUtils.getCardUri(config);
        String origin = cardUri.getScheme() + "://" + cardUri.getRawAuthority();
        return WellKnownAgentCardResolver.builder().baseUrl(origin).relativeCardPath(cardUri.getRawPath())
                .authHeaders(MapUtil.emptyIfNull(config.getAuthHeaders())).build();
    }

    /**
     * 追加一段回复正文并下发增量；空文本忽略
     */
    private static void append(StringBuilder reply, String text, Consumer<String> deltaConsumer) {
        if (StrUtil.isEmpty(text)) {
            return;
        }
        reply.append(text);
        deltaConsumer.accept(text);
    }

    /**
     * 获得调用失败的提示：取异常或根因的信息，最长 300 字
     */
    private static String getErrorMessage(Throwable error) {
        Throwable root = ExceptionUtil.getRootCause(error);
        String message = StrUtil.blankToDefault(error.getMessage(), root.getMessage());
        return StrUtil.maxLength(StrUtil.blankToDefault(message, error.getClass().getSimpleName()), 300);
    }

    /**
     * 给发往远端的请求补上鉴权请求头
     */
    private static class HeaderInterceptor extends ClientCallInterceptor {

        private final Map<String, String> authHeaders;

        HeaderInterceptor(Map<String, String> authHeaders) {
            this.authHeaders = authHeaders;
        }

        @Override
        public PayloadAndHeaders intercept(String methodName, Object payload, Map<String, String> headers,
                                           AgentCard agentCard, ClientCallContext clientCallContext) {
            Map<String, String> merged = new LinkedHashMap<>(MapUtil.emptyIfNull(headers));
            merged.putAll(authHeaders);
            return new PayloadAndHeaders(payload, merged);
        }

    }

}
