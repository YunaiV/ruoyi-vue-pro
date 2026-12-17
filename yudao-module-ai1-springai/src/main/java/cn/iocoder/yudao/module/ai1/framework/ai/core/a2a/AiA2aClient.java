package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ClassLoaderUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiA2aTypeEnum;
import cn.iocoder.yudao.module.ai1.util.AiA2aUtils;
import com.google.common.collect.ImmutableList;
import org.a2aproject.sdk.A2A;
import org.a2aproject.sdk.client.Client;
import org.a2aproject.sdk.client.ClientEvent;
import org.a2aproject.sdk.client.MessageEvent;
import org.a2aproject.sdk.client.TaskEvent;
import org.a2aproject.sdk.client.TaskUpdateEvent;
import org.a2aproject.sdk.client.config.ClientConfig;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransport;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransportConfig;
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext;
import org.a2aproject.sdk.spec.A2AClientError;
import org.a2aproject.sdk.spec.A2AClientException;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.AgentInterface;
import org.a2aproject.sdk.spec.Artifact;
import org.a2aproject.sdk.spec.Message;
import org.a2aproject.sdk.spec.Part;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TaskArtifactUpdateEvent;
import org.a2aproject.sdk.spec.CancelTaskParams;
import org.a2aproject.sdk.spec.TaskStatus;
import org.a2aproject.sdk.spec.TaskStatusUpdateEvent;
import org.a2aproject.sdk.spec.TextPart;
import org.a2aproject.sdk.spec.UpdateEvent;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_CALL_FAIL;

/**
 * 远端 A2A 智能体的客户端：基于 A2A 官方 Java SDK（A2A 协议 1.0，JSON-RPC 绑定）
 *
 * 只做客户端：读取 Agent Card → 发送一条用户消息 → 把远端的回复折算成正文增量。每次调用新建、用完关闭，不缓存连接
 *
 * @author 芋道源码
 */
@Slf4j
public class AiA2aClient {

    /**
     * 等待远端事件的轮询间隔：每次醒来都检查本次生成是否已停止
     */
    private static final long POLL_INTERVAL_MILLIS = 500;
    /**
     * 等待远端事件的最长间隔
     */
    private static final long TIMEOUT_MILLIS = TimeUnit.MINUTES.toMillis(10);
    /**
     * 远端回复结束的标记
     */
    private static final Object DONE = new Object();
    /**
     * Nacos 客户端的类名：按需引入 nacos-client 后才能使用 Nacos 注册中心
     */
    private static final String NACOS_AI_SERVICE_CLASS = "com.alibaba.nacos.api.ai.AiService";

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
        // 1. 读取 Agent Card
        AgentCard card = getAgentCard(config);
        // 只向声明支持 1.0 的 JSON-RPC 接口发送消息，避免将 1.0 请求发到 0.3 地址
        AgentInterface endpoint = card.supportedInterfaces().stream()
                .filter(item -> "JSONRPC".equals(item.protocolBinding()) && "1.0".equals(item.protocolVersion()))
                .findFirst().orElseThrow(() -> exception(AGENT_A2A_CALL_FAIL, "远端未提供 A2A 1.0 JSON-RPC 接口"));
        card = AgentCard.builder(card).supportedInterfaces(Collections.singletonList(endpoint)).build();
        // 鉴权请求头：读取 Agent Card、发送消息都带上；Nacos 注册中心没有这一项
        Map<String, String> headers = AiA2aTypeEnum.isNacos(config.getType()) ? Collections.emptyMap()
                : MapUtil.emptyIfNull(config.getAuthHeaders());
        ClientCallContext callContext = new ClientCallContext(Collections.emptyMap(), headers);

        // 2. 发送消息：SDK 在自己的线程回调，这里转到调用线程消费，便于响应停止
        BlockingQueue<Object> queue = new LinkedBlockingQueue<>();
        AiA2aReplyCollector collector = new AiA2aReplyCollector(deltaConsumer);
        Client client = null;
        boolean success = false;
        try {
            client = Client.builder(card).withTransport(JSONRPCTransport.class, new JSONRPCTransportConfig())
                    .clientConfig(new ClientConfig.Builder().setAcceptedOutputModes(ImmutableList.of("text")).build()).build();
            client.sendMessage(A2A.createUserTextMessage(text, contextId, null),
                    ImmutableList.of((event, agentCard) -> queue.add(event)),
                    error -> queue.add(error != null ? error : DONE), callContext);
            if (!card.capabilities().streaming()) {
                // 非流式：结果已经同步回调，没有结束信号
                queue.add(DONE);
            }
            // 3. 逐个消费事件，直到回复结束。远端给出终态后，SDK 会主动断开事件流并回调一次「请求已取消」，不再读取即可
            long deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
            while (!collector.isFinished()) {
                activeChecker.run();
                Object item = queue.poll(POLL_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
                if (item == null) {
                    if (System.currentTimeMillis() > deadline) {
                        throw exception(AGENT_A2A_CALL_FAIL, "等待远端回复超时");
                    }
                    continue;
                }
                if (item == DONE) {
                    break;
                }
                deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
                if (item instanceof Throwable) {
                    Throwable error = (Throwable) item;
                    throw exception(AGENT_A2A_CALL_FAIL, getErrorMessage(error));
                }
                accept(collector, (ClientEvent) item);
            }
            // 4. 回复结束时任务仍未结束（非流式即使 blocking 也可能返回 working，事件流也可能提前断开）：
            // 已下发的只是进度或部分产物，按调用失败处理，并在 finally 里取消远端任务
            collector.validateFinished();
            if (collector.getReply().isEmpty()) {
                throw exception(AGENT_A2A_CALL_FAIL, "远端没有返回文本内容");
            }
            success = true;
            return collector.getReply();
        } catch (InterruptedException e) {
            // 停止生成时线程被中断：恢复中断标志，由存活检查抛出停止
            Thread.currentThread().interrupt();
            activeChecker.run();
            throw exception(AGENT_A2A_CALL_FAIL, "调用被中断");
        } catch (A2AClientException | A2AClientError e) {
            // SDK 的调用异常按调用失败处理；增量消费者抛出的停止等异常原样抛出
            throw exception(AGENT_A2A_CALL_FAIL, getErrorMessage(e));
        } finally {
            if (client != null) {
                if (!success) {
                    cancelTaskQuietly(client, collector.getTaskId(), callContext);
                }
                client.close();
            }
        }
    }

    /**
     * 读取远端的 Agent Card：Nacos 注册中心或 Well-Known 地址
     */
    private static AgentCard getAgentCard(AiAgentDO.A2aConfig config) {
        try {
            // 情况一：Nacos 注册中心
            if (AiA2aTypeEnum.isNacos(config.getType())) {
                if (!ClassLoaderUtil.isPresent(NACOS_AI_SERVICE_CLASS)) {
                    throw exception(AGENT_A2A_CALL_FAIL, "未引入 nacos-client 依赖，不能使用 Nacos 注册中心");
                }
                return AiA2aNacosCardResolver.getAgentCard(config);
            }
            // 情况二：Well-Known 地址。SDK 会用路径覆盖服务地址里的路径，这里先拼成完整地址，再拆成「源 + 路径」传入
            URI cardUri = AiA2aUtils.getCardUri(config);
            String origin = cardUri.getScheme() + "://" + cardUri.getRawAuthority();
            return A2A.getAgentCard(origin, cardUri.getRawPath(), MapUtil.emptyIfNull(config.getAuthHeaders()));
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            throw exception(AGENT_A2A_CALL_FAIL, "读取 Agent Card 失败：" + getErrorMessage(e));
        }
    }

    /**
     * 把远端事件交给回复收集器：直接回复的消息、任务快照、任务的产物分块与状态更新
     */
    private static void accept(AiA2aReplyCollector collector, ClientEvent event) {
        // 情况一：远端不建任务，直接回复消息
        if (event instanceof MessageEvent) {
            MessageEvent messageEvent = (MessageEvent) event;
            collector.onMessage(getText(messageEvent.getMessage()));
            return;
        }
        // 情况二：任务快照
        if (event instanceof TaskEvent) {
            TaskEvent taskEvent = (TaskEvent) event;
            Task task = taskEvent.getTask();
            StringBuilder artifactText = new StringBuilder();
            CollUtil.emptyIfNull(task.artifacts()).forEach(artifact -> artifactText.append(getText(artifact)));
            collector.onTask(task.id(), getState(task.status()), getStatusText(task.status()), artifactText.toString());
            return;
        }
        // 情况三：任务的产物分块、状态更新
        if (event instanceof TaskUpdateEvent) {
            TaskUpdateEvent taskUpdateEvent = (TaskUpdateEvent) event;
            UpdateEvent updateEvent = taskUpdateEvent.getUpdateEvent();
            if (updateEvent instanceof TaskArtifactUpdateEvent) {
                TaskArtifactUpdateEvent artifactUpdateEvent = (TaskArtifactUpdateEvent) updateEvent;
                collector.onArtifactUpdate(getText(artifactUpdateEvent.artifact()));
            } else if (updateEvent instanceof TaskStatusUpdateEvent) {
                TaskStatusUpdateEvent statusUpdateEvent = (TaskStatusUpdateEvent) updateEvent;
                collector.onStatusUpdate(getState(statusUpdateEvent.status()), getStatusText(statusUpdateEvent.status()));
            }
        }
    }

    /**
     * 获得任务状态的取值；没有状态时返回 null
     */
    private static String getState(TaskStatus status) {
        if (status == null || status.state() == null) {
            return null;
        }
        // SDK 1.0 使用 TASK_STATE_INPUT_REQUIRED 等枚举，收集器沿用 input-required 等状态值
        String state = StrUtil.removePrefix(status.state().name(), "TASK_STATE_");
        return "UNSPECIFIED".equals(state) ? "unknown" : state.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * 获得任务状态附带消息的文本；没有状态时返回 null
     */
    private static String getStatusText(TaskStatus status) {
        return status != null ? getText(status.message()) : null;
    }

    /**
     * 获得消息的文本；消息为空时返回 null
     */
    private static String getText(Message message) {
        return message != null ? getText(message.parts()) : null;
    }

    /**
     * 获得产物的文本；产物为空时返回 null
     */
    private static String getText(Artifact artifact) {
        return artifact != null ? getText(artifact.parts()) : null;
    }

    /**
     * 拼接文本分块；文件、结构化数据分块不处理
     */
    private static String getText(List<Part<?>> parts) {
        StringBuilder text = new StringBuilder();
        CollUtil.emptyIfNull(parts).forEach(part -> {
            if (part instanceof TextPart && ((TextPart) part).text() != null) {
                TextPart textPart = (TextPart) part;
                text.append(textPart.text());
            }
        });
        return text.toString();
    }

    /**
     * 调用没有正常结束（停止、失败、超时）时，通知远端取消任务；失败只记录日志
     */
    private static void cancelTaskQuietly(Client client, String taskId, ClientCallContext callContext) {
        if (taskId == null) {
            return;
        }
        // 停止生成时线程带着中断标志，先清除再发请求，之后恢复
        boolean interrupted = Thread.interrupted();
        try {
            client.cancelTask(new CancelTaskParams(taskId), callContext);
        } catch (Exception e) {
            log.warn("[cancelTaskQuietly][远端任务({}) 取消失败：{}]", taskId, getErrorMessage(e));
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * 获得失败原因：优先取异常自身的信息，其次取根因，最长 300 个字符
     */
    private static String getErrorMessage(Throwable error) {
        Throwable root = ExceptionUtil.getRootCause(error);
        String message = StrUtil.blankToDefault(error.getMessage(), root.getMessage());
        return StrUtil.maxLength(StrUtil.blankToDefault(message, error.getClass().getSimpleName()), 300);
    }

}
