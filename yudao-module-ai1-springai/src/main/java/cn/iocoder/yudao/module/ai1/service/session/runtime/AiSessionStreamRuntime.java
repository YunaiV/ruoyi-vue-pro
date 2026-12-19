package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.thread.ExecutorBuilder;
import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.advisor.AiRequestLogAdvisor;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.tool.AiToolCallbackRecorder;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
<<<<<<< HEAD
=======
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolSearchAdvisor;
import cn.iocoder.yudao.module.ai1.util.AiA2aUtils;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiDocumentUtils;
import cn.iocoder.yudao.module.ai1.util.FileTypeUtils;
import cn.iocoder.yudao.module.ai1.util.AiReasoningUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import javax.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.*;
import org.redisson.client.codec.StringCodec;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
<<<<<<< HEAD
=======
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.util.MimeTypeUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AI 会话流运行时：会话流的「投递 / 续传入口 + 生成 worker + 结果流 + SSE 转发」一体
 *
 * 【完整流程】
 * 1. 发送（请求侧，由 AiSessionMessageService 调用）：{@link #submit} 投递任务（XADD 任务队列）→ {@link #open} 打开 SSE 连接
 * 2. 生成（worker 侧，{@link #start} 拉起的消费线程）：{@link #consumeLoop} → {@link #handleTask} → {@link #generate}；
 *    内容分块经 {@link AiSessionMessagePartBuffer} 增量写入结果流，结束后回填助手消息并 XACK
 * 3. 下发与续传（连接侧）：{@link #streamResult} 从结果流 XREAD 转发为 SSE；携带 lastEventId 时从断点之后重放，不重新生成
 * 4. 停止（请求侧）：{@link #cancel} 按助手消息写入停止意图并广播，执行节点中断生成；排队中的任务直接收尾
 *
 * 【关键约定】
 * 1. 助手消息编号同时作为结果流标识；生成与连接解耦，任意节点都可以转发、续传，worker 可独立扩容
 * 2. 投递时存在租户则携带 tenantId，worker 统一在 {@link TenantUtils#execute(Long, Runnable)} 中执行；关闭多租户时不携带，按空租户上下文执行；
 *    禁止使用 executeIgnore（关闭租户过滤会导致跨租户读取）
 * 3. 结果流与 SSE 事件的 data 统一为 JSON 文本，见 {@link AiSessionStreamEventEnum}
 * 4. 工具只经 {@link AiToolProvider} 装配，运行时不直接依赖 Skills、MCP、知识库、联网的实现
 * 5. 使用 Redisson 原生 RStream + StringCodec：字段按纯字符串存储（项目 RedisTemplate 的 JSON 序列化会破坏 Stream 字段）；
 *    不使用 Spring Data 的 opsForStream，因为 Redisson 适配层在阻塞读取无数据时会抛 ClassCastException，
 *    且阻塞时长超过命令超时会占满连接池
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSessionStreamRuntime implements SmartLifecycle {

    /**
     * SSE 转发线程名前缀
     */
    private static final String SSE_THREAD_NAME_PREFIX = "ai1-session-sse-";
    /**
     * 生成 worker 线程名前缀，完整线程名为「前缀 + 消费者名」
     */
    private static final String WORKER_THREAD_NAME_PREFIX = "ai1-session-";
    /**
     * 停止意图检查线程名
     */
    private static final String STOP_THREAD_NAME = "ai1-session-stop-";

    /**
     * 任务队列最大长度（近似裁剪）
     */
    private static final int TASK_STREAM_MAX_LENGTH = 5000;
    /**
     * XREAD 阻塞窗口，单位：毫秒；即空闲心跳间隔，需小于 Redis 超时时间
     */
    private static final long READ_BLOCK_MILLIS = 5000;
    /**
     * 结果流单次读取条数
     */
    private static final int READ_BATCH_SIZE = 50;
    /**
     * 超时任务认领间隔，单位：毫秒
     */
    private static final long RECLAIM_INTERVAL_MILLIS = 60_000;
    /**
     * 超时任务认领的空闲阈值缓冲，单位：毫秒；空闲阈值 = SSE 连接超时 + 缓冲，执行锁另行保护在途任务
     */
    private static final long RECLAIM_IDLE_BUFFER_MILLIS = 60_000;
    /**
     * 超时任务单次认领条数
     */
    private static final int RECLAIM_BATCH_SIZE = 100;
    /**
     * worker 消费异常后的退避时长，单位：毫秒
     */
    private static final long CONSUME_ERROR_BACKOFF_MILLIS = 1000;
    /**
     * worker 停止时，等待单个消费线程退出的最长时长，单位：毫秒
     */
    private static final long WORKER_JOIN_TIMEOUT_MILLIS = 3000;
    /**
     * 结果流连续读取失败的最大次数，达到后中断转发
     */
    private static final int READ_ERROR_MAX_COUNT = 3;
    /**
     * 结果流读取失败后的重试间隔，单位：毫秒
     */
    private static final long READ_ERROR_BACKOFF_MILLIS = 500;

    /**
     * 停止意图的检查间隔，单位：毫秒；兜底停止通知在订阅断开期间丢失
     */
    private static final long STOP_CHECK_INTERVAL_MILLIS = 1000;

    /**
     * 结果流丢失判定：转发到连接超时前该时长，结果流仍不存在时，判定任务丢失（预留两个阻塞读窗口，保证 error 能在连接超时前送达）
     *
     * 注意：结果流在 worker 开始执行时才创建；任务仍在队列中排队、尚未被 worker 取走时不判定丢失，
     * 本次转发到连接超时结束，由客户端续传后再次检查，见 {@link #isTaskQueued(Long)}
     */
    private static final long LOST_CHECK_ADVANCE_MILLIS = READ_BLOCK_MILLIS * 2;
    /**
     * 排队检查时，最多读取的未消费任务数：只在判定丢失、超时前读取一次，不扫描整个队列
     */
    private static final int QUEUED_CHECK_BATCH_SIZE = 50;

    /**
     * 估算 Token 数时，每个 Token 对应的字符数：中英文混合按 2 个字符估算，宁可少带历史也不超出上下文
     */
    private static final int CHARS_PER_TOKEN = 2;

    /**
     * 结果流丢失时的错误提示
     */
    static final String LOST_MESSAGE = "生成任务已丢失，请重新发送";

    /**
     * worker 中断后的错误提示；保留部分内容，不重新生成以免输出或工具调用重复
     */
    static final String INTERRUPTED_MESSAGE = "生成任务已中断，请重新发送";

    /**
     * 人工停止的提示：只用于运行上下文区分停止原因，不写入正文
     */
    static final String TERMINATED_NOTICE = "本条回复已被人工终止";
    /**
     * 生成失败的提示；不拼接原始异常
     */
    static final String FAILED_NOTICE = "本条回复生成失败";

    /**
     * SSE 转发异常的提示；只是连接异常，后台生成不受影响，可刷新后续传
     */
    static final String TRANSPORT_ERROR_MESSAGE = "会话连接异常，请刷新后重试";

    /**
     * 空数据的 JSON 文本，用于 ping 等无数据事件
     */
    private static final String EMPTY_DATA = "\"\"";

    /**
     * 附件消息模板
     */
    private static final String ATTACHMENT_USER_MESSAGE_TEMPLATE = "使用 <Attachment></Attachment> 标记用户本轮上传的附件内容:\n\n%s\n\n"
            + "回答要求：\n- 避免提及 <Attachment></Attachment> 附件的编码格式。";

    private static final String FIELD_MESSAGE_ID = "messageId";
    private static final String FIELD_AGENT_ID = "agentId";
    private static final String FIELD_SESSION_ID = "sessionId";
    private static final String FIELD_CONTENT = "content";
    private static final String FIELD_WEB_SEARCH = "webSearch";
    private static final String FIELD_ATTACHMENT_URLS = "attachmentUrls";
    private static final String FIELD_REASONING_LEVEL = "reasoningLevel";
    private static final String FIELD_TENANT_ID = "tenantId";
    private static final String FIELD_TYPE = "type";
    private static final String FIELD_DATA = "data";

    @Resource
    private RedissonClient redissonClient;
    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionMessageService sessionMessageService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionService sessionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiRequestLogService requestLogService;
    @Resource
    private AiMemoryTool memoryTool;

    /**
     * 工具提供方：Skills、MCP、知识库、联网等，按 Spring 注入顺序装配
     */
    @Resource
    private List<AiToolProvider> toolProviders;

    /**
     * 结果流 TTL 上次续期时刻：助手消息编号 → 毫秒时间戳，用于 EXPIRE 节流
     */
    private final Map<Long, Long> resultExpireTimes = new ConcurrentHashMap<>();
    /**
     * 本节点执行中的生成：助手消息编号 → 运行上下文，供停止时中断生成线程
     */
    private final Map<Long, RunContext> runContexts = new ConcurrentHashMap<>();
    /**
     * 实例标识，消费者名按「实例 + 序号」隔离
     */
    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    /**
     * 生成 worker 消费线程列表，停止时逐个等待退出
     */
    private final List<Thread> workers = new ArrayList<>();
    /**
     * 是否运行中：worker 主循环以此判断是否继续消费，停止时置为 false
     */
    private volatile boolean running = false;
    /**
     * SSE 转发线程池：单个转发阻塞于 XREAD 直到流结束，用有界池控制并发
     */
    private ExecutorService sseExecutor;
    /**
     * 停止通知的订阅编号
     */
    private Integer stopListenerId;
    /**
     * 停止意图的定时检查线程
     */
    private ScheduledExecutorService stopChecker;

    // ==================== 生命周期 ====================

    /**
     * 启动：建 SSE 转发线程池 → 初始化任务消费组 → 拉起 worker 消费线程
     *
     * 使用 SmartLifecycle 而非 @PostConstruct：worker 依赖其他 Bean 与 Redis，需在容器刷新完成后启动
     */
    @Override
    public void start() {
        // 1. 创建 SSE 转发线程池
        // 使用 SynchronousQueue（队列容量为 0）：否则线程池在队列未满前不会扩容到 maxPoolSize，且长连接排队同样不可接受；
        // 并发已满时直接拒绝（AbortPolicy），由 open 返回“服务繁忙”
        int maxConnections = aiProperties.getSession().getSse().getMaxConnections();
        sseExecutor = ExecutorBuilder.create()
                .setCorePoolSize(Math.max(1, maxConnections / 8)).setMaxPoolSize(maxConnections)
                .useSynchronousQueue()
                .setThreadFactory(ThreadUtil.newNamedThreadFactory(SSE_THREAD_NAME_PREFIX, false))
                .build();

        // 2. 初始化任务消费组
        initTaskGroup();

        // 3. 订阅停止通知，即时中断本节点的生成；通知不持久，另定时检查停止意图兜底
        // 中断交给检查线程执行，避免 Redisson 订阅线程等待增量回调
        stopChecker = Executors.newSingleThreadScheduledExecutor(ThreadUtil.newNamedThreadFactory(STOP_THREAD_NAME, true));
        stopChecker.scheduleWithFixedDelay(this::checkStopRequests,
                STOP_CHECK_INTERVAL_MILLIS, STOP_CHECK_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
        stopListenerId = getStopTopic().addListener(String.class,
                (channel, messageId) -> stopChecker.execute(() -> cancelRunContext(Convert.toLong(messageId))));

        // 4. 拉起 worker 消费线程，消费者名按「实例 + 序号」隔离
        running = true;
        int workerCount = aiProperties.getSession().getWorker().getCount();
        for (int i = 0; i < workerCount; i++) {
            String consumer = "worker-" + instanceId + "-" + i;
            Thread thread = ThreadUtil.newThread(() -> consumeLoop(consumer), WORKER_THREAD_NAME_PREFIX + consumer, true);
            workers.add(thread);
            thread.start();
        }
        log.info("[start][会话 worker 启动完成，实例({}) 数量({})]", instanceId, workerCount);
    }

    /**
     * 停止：置停止标志，取消停止订阅，中断本节点执行中的生成，等待各消费线程退出（每个最多 3s），最后关闭 SSE 转发线程池
     *
     * 中断的生成保留部分内容并标记失败，不会被其他节点认领后重新生成
     */
    @Override
    public void stop() {
        // 1. 先置停止标志，再在 runContexts 锁内取快照：与 registerRunContext 互斥，
        //    之后登记的上下文由登记方自行中断，不会漏掉阻塞读取刚返回、尚未登记的任务
        running = false;
        if (stopListenerId != null) {
            try {
                getStopTopic().removeListener(stopListenerId);
            } catch (Exception e) {
                log.warn("[stop][停止通知取消订阅失败]", e);
            }
        }
        if (stopChecker != null) {
            stopChecker.shutdownNow();
        }
        List<RunContext> contexts;
        synchronized (runContexts) {
            contexts = new ArrayList<>(runContexts.values());
        }
        contexts.forEach(context -> context.cancel(INTERRUPTED_MESSAGE));
        // 2. 等待消费线程退出
        for (Thread worker : workers) {
            try {
                worker.join(WORKER_JOIN_TIMEOUT_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        workers.clear();
        if (sseExecutor != null) {
            sseExecutor.shutdown();
        }
        log.info("[stop][会话 worker 已停止，实例({})]", instanceId);
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 初始化任务消费组（幂等）：Stream 不存在时一并创建（MKSTREAM），消费组已存在（BUSYGROUP）视为正常
     */
    private void initTaskGroup() {
        try {
            getTaskStream().createGroup(StreamCreateGroupArgs.name(RedisKeyConstants.SESSION_TASK_GROUP).id(StreamMessageId.ALL).makeStream());
        } catch (Exception e) {
            if (!isRedisError(e, "BUSYGROUP")) {
                log.warn("[initTaskGroup][会话任务消费组初始化失败]", e);
            }
        }
    }

    private static boolean isRedisError(Throwable e, String code) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (StrUtil.contains(cause.getMessage(), code)) {
                return true;
            }
        }
        return false;
    }

    // ==================== 投递 / 连接入口 ====================

    /**
     * 投递生成任务
     *
     * @param messageId 助手消息编号，即结果流标识
     * @param agentId   Agent 编号
     * @param sessionId 会话编号
     * @param content   用户提问内容
     * @param webSearch 本轮是否提供联网搜索
     * @param attachmentUrls 本轮附件地址数组
     * @param reasoningLevel 本轮思考档位，为空时使用模型默认档位
     */
<<<<<<< HEAD
    public void submit(Long messageId, Long agentId, Long sessionId, String content, boolean webSearch,
                       List<String> attachmentUrls, String reasoningLevel) {
=======
    public void submit(Long messageId, Long agentId, Long sessionId, String content, List<String> attachmentUrls) {
        submit(messageId, agentId, sessionId, content, attachmentUrls, false, false);
    }

    /**
     * 投递续接任务：用户回答 ask_question 后，在续接占位上按原 tool call 继续生成
     *
     * 与普通任务共用队列、执行锁与收尾；上下文按会话历史还原（原提问 + 带回答的 tool call），不再追加当前提问与附件。
     * 同一占位重复投递是安全的：执行锁、消息状态与结果流保证只生成一次
     *
     * @param messageId      续接占位的助手消息编号，即结果流标识
     * @param agentId        Agent 编号
     * @param sessionId      会话编号
     */
    public void submitContinuation(Long messageId, Long agentId, Long sessionId) {
        submit(messageId, agentId, sessionId, "", null, true, false);
    }

    /**
     * 投递续轮任务：根会话空闲时，读取已结束的后台子 Agent 结果继续回复
     *
     * 与普通任务共用队列、执行锁与收尾；上下文按会话历史还原，后台结果以通知追加在最后，没有用户提问
     *
     * @param messageId 续轮占位的助手消息编号，即结果流标识
     * @param agentId   Agent 编号
     * @param sessionId 会话编号
     */
    public void submitModelOnly(Long messageId, Long agentId, Long sessionId) {
        submit(messageId, agentId, sessionId, "", null, false, true);
    }

    /**
     * 投递生成任务：组装任务字段后写入任务队列
     */
    private void submit(Long messageId, Long agentId, Long sessionId, String content,
                        List<String> attachmentUrls, boolean continuation, boolean modelOnly) {
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        // 1. 组装任务字段
        Map<String, String> fields = new LinkedHashMap<>();
        // 1.1 租户可选：存在租户才携带，关闭多租户时 worker 直接执行
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId != null) {
            fields.put(FIELD_TENANT_ID, String.valueOf(tenantId));
        }
        // 1.2 生成所需的业务字段
        fields.put(FIELD_MESSAGE_ID, String.valueOf(messageId));
        fields.put(FIELD_AGENT_ID, String.valueOf(agentId));
        fields.put(FIELD_SESSION_ID, String.valueOf(sessionId));
        fields.put(FIELD_CONTENT, content);
        fields.put(FIELD_WEB_SEARCH, String.valueOf(webSearch));
        if (CollUtil.isNotEmpty(attachmentUrls)) {
            fields.put(FIELD_ATTACHMENT_URLS, JsonUtils.toJsonString(attachmentUrls));
        }
        if (StrUtil.isNotBlank(reasoningLevel)) {
            fields.put(FIELD_REASONING_LEVEL, reasoningLevel);
        }

        // 2. 投递到任务队列，超过最大长度时近似裁剪最早的任务
        getTaskStream().add(StreamAddArgs.entries(fields).trimNonStrict().maxLen(TASK_STREAM_MAX_LENGTH).noLimit());
    }

    /**
     * 打开 SSE 连接：从结果流 lastEventId 之后转发（为空则从头重放），生成由 worker 异步完成
     *
     * @param messageId   助手消息编号
     * @param lastEventId 已收到的最后一个事件编号，可为空
     * @return SSE 连接
     */
    public SseEmitter open(Long messageId, String lastEventId) {
        SseEmitter emitter = new SseEmitter(aiProperties.getSession().getStream().getTimeoutMs());
        // 转发线程没有租户上下文，判定任务丢失后回写消息时使用
        Long tenantId = TenantContextHolder.getTenantId();
        try {
            sseExecutor.execute(() -> {
                try {
                    // 发送失败后由 Servlet 容器清理连接，不能再次 complete，避免与请求回收竞争
                    if (streamResult(emitter, messageId, lastEventId, tenantId)) {
                        emitter.complete();
                    }
                } catch (Exception e) {
                    // 只是转发异常，不改动消息状态，也不按生成失败提示
                    log.warn("[open][助手消息({}) 会话流转发异常]", messageId, e);
                    sendErrorAndComplete(emitter, TRANSPORT_ERROR_MESSAGE);
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("[open][会话流转发并发已满，助手消息({})]", messageId);
            sendErrorAndComplete(emitter, "服务繁忙，请稍后重试");
        }
        return emitter;
    }

    /**
     * 返回只包含 error 终态的 SSE 连接，用于请求校验失败等场景
     *
     * @param message 错误提示
     * @return SSE 连接
     */
    public SseEmitter error(String message) {
        SseEmitter emitter = new SseEmitter(aiProperties.getSession().getStream().getTimeoutMs());
        sendErrorAndComplete(emitter, message);
        return emitter;
    }

    // ==================== 停止 ====================

    /**
     * 停止会话中生成中的助手消息
     *
     * 按助手消息写入停止意图并广播，覆盖其他节点执行中、排队中的任务
     *
     * @param sessionId 会话编号
     */
    public void cancel(Long sessionId) {
        // 1. 按请求时刻定位生成中的助手消息；之后发送的新一轮不受影响
        List<Long> messageIds = sessionMessageService.getGeneratingAssistantMessageIdList(sessionId);
        Duration ttl = Duration.ofSeconds(aiProperties.getSession().getStream().getTtlSeconds());
        for (Long messageId : messageIds) {
            // 2.1 写入停止意图：worker 执行前、执行中都会检查，与结果流的过期时间一致
            getStopBucket(messageId).set("1", ttl);
            // 2.2 广播停止通知，执行节点即时中断
            getStopTopic().publish(String.valueOf(messageId));
            // 2.3 没有 worker 执行时（排队中，或 worker 已退出），直接收尾
            cancelQueuedTask(messageId);
        }
    }

    /**
     * 收尾无人执行的任务：抢到执行锁说明没有 worker 在生成，保留已有结果并标记已停止
     *
     * 任务记录仍在队列中，之后由 worker 按「已回填」补齐终态并确认，不再调用模型
     */
    private void cancelQueuedTask(Long messageId) {
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return;
        }
        try {
            AiSessionMessageDO message = sessionMessageService.getSessionMessage(messageId);
            if (message == null || !AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
                return;
            }
            Integer status = AiSessionMessageStatusEnum.STOPPED.getStatus();
            saveAssistantMessage(messageId, message.getSessionId(), readPartialResult(messageId), null, status);
            appendDone(messageId, status);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 收尾超时的孤儿生成：任务记录被裁剪或丢失时，助手消息会一直停在生成中，阻塞长期记忆归档
     *
     * 超时阈值与超时任务认领一致，已投递给 worker 的任务记录此前已被认领收尾；
     * 任务仍在队列中排队（worker 繁忙尚未取走）时不是孤儿，保留生成中；
     * 先判定超时、排队再抢执行锁，避免短暂持锁使 worker 把排队中的新任务误判为在途而跳过
     *
     * @param message 生成中的助手消息
     * @return 是否已不在生成中；仍在执行或未超时时返回 false
     * @throws IllegalStateException 收尾期间执行锁失效，由归档按单个用户失败处理
     */
    public boolean failStaleMessage(AiSessionMessageDO message) {
        // 1. 未超时直接保留，不加锁
        if (!isStaleMessage(message)) {
            return false;
        }
        // 2.1 任务仍在队列中排队：worker 繁忙尚未取走，不是孤儿
        Long messageId = message.getId();
        if (isTaskQueued(messageId)) {
            log.info("[failStaleMessage][助手消息({}) 生成任务仍在队列中排队，保留生成中]", messageId);
            return false;
        }
        // 2.2 抢不到执行锁说明仍有 worker 在生成
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return false;
        }
        long ownerThreadId = Thread.currentThread().getId();
        try {
            // 3. 锁内重新读取，期间可能已被 worker 完成
            AiSessionMessageDO current = sessionMessageService.getSessionMessage(messageId);
            if (current == null || !AiSessionMessageStatusEnum.isGenerating(current.getStatus())) {
                return true;
            }
            if (!isStaleMessage(current)) {
                return false;
            }
            // 4. 与接管任务的收尾一致：保留部分结果并标记失败，再写入 error、done；
            //    每次写入前校验执行权，锁失效后由新持有者处理，不再改动消息或结果流
            log.warn("[failStaleMessage][助手消息({}) 生成超时且无 worker 执行，标记中断]", messageId);
            interruptTask(messageId, current.getSessionId(), lock, ownerThreadId);
            return true;
        } finally {
            if (lock.isHeldByThread(ownerThreadId)) {
                lock.unlock();
            }
        }
    }

    private boolean isStaleMessage(AiSessionMessageDO message) {
        if (!AiSessionMessageRoleEnum.isAssistant(message.getRole()) || message.getCreateTime() == null) {
            return false;
        }
        long staleMillis = aiProperties.getSession().getStream().getTimeoutMs() + RECLAIM_IDLE_BUFFER_MILLIS;
        return message.getCreateTime().isBefore(LocalDateTime.now().minus(Duration.ofMillis(staleMillis)));
    }

    /**
     * 登记运行上下文；节点已停机时立即中断
     *
     * 与 {@link #stop} 的快照在同一把锁内：要么被快照中断，要么在此看到停止标志
     */
    private void registerRunContext(Long messageId, RunContext context) {
        synchronized (runContexts) {
            runContexts.put(messageId, context);
            if (!running) {
                context.cancel(INTERRUPTED_MESSAGE);
            }
        }
    }

    /**
     * 中断本节点执行中的生成；不在本节点执行时忽略
     */
    private void cancelRunContext(Long messageId) {
        RunContext context = messageId != null ? runContexts.get(messageId) : null;
        if (context != null) {
            context.cancel(TERMINATED_NOTICE);
        }
    }

    /**
     * 定时检查本节点执行中的生成是否有停止意图，兜底订阅断开期间丢失的停止通知
     */
    private void checkStopRequests() {
        runContexts.keySet().forEach(messageId -> {
            try {
                if (getStopBucket(messageId).isExists()) {
                    cancelRunContext(messageId);
                }
            } catch (Exception e) {
                log.warn("[checkStopRequests][助手消息({}) 停止意图检查失败]", messageId, e);
            }
        });
    }

    // ==================== worker 消费 ====================

    /**
     * worker 主循环：周期性认领超时遗留任务，其余时间阻塞消费新任务；异常时退避 1s，保证长期稳定
     */
    private void consumeLoop(String consumer) {
        long lastReclaimTime = 0L;
        while (running) {
            try {
                // 1. 到达认领间隔时，先接管其他 worker 遗留的超时任务
                long now = System.currentTimeMillis();
                if (now - lastReclaimTime >= RECLAIM_INTERVAL_MILLIS) {
                    lastReclaimTime = now;
                    reclaimTasks(consumer).forEach((recordId, fields) -> handleTask(recordId, fields, true));
                }

                // 2. 阻塞读取从未投递过的新任务，每次一条，处理完再读取下一条
                Map<StreamMessageId, Map<String, String>> records = getTaskStream().readGroup(RedisKeyConstants.SESSION_TASK_GROUP, consumer,
                        StreamReadGroupArgs.neverDelivered().count(1).timeout(Duration.ofMillis(READ_BLOCK_MILLIS)));
                if (records != null) {
                    records.forEach(this::handleTask);
                }
            } catch (Throwable e) {
                // 3. 已停止时直接退出；否则记录异常并退避，避免 Redis 故障时空转
                if (!running) {
                    return;
                }
                log.warn("[consumeLoop][会话 worker({}) 消费异常]", consumer, e);
                // 任务队列被删除（如 Redis 清库）后消费组随之丢失，重建后继续消费
                if (isRedisError(e, "NOGROUP")) {
                    initTaskGroup();
                }
                ThreadUtil.sleep(CONSUME_ERROR_BACKOFF_MILLIS);
            }
        }
    }

    /**
     * 认领长时间未确认的任务；PEL 空闲时长不代表生成已停止，接管后仍需获取消息执行锁
     */
    private Map<StreamMessageId, Map<String, String>> reclaimTasks(String consumer) {
        Duration minIdle = Duration.ofMillis(aiProperties.getSession().getStream().getTimeoutMs() + RECLAIM_IDLE_BUFFER_MILLIS);
        try {
            // 1. 查询空闲超过阈值的待确认任务
            RStream<String, String> taskStream = getTaskStream();
            List<PendingEntry> pendingEntries = taskStream.listPending(StreamPendingRangeArgs.groupName(RedisKeyConstants.SESSION_TASK_GROUP)
                    .startId(StreamMessageId.MIN).endId(StreamMessageId.MAX).count(RECLAIM_BATCH_SIZE).idleTime(minIdle));
            if (CollUtil.isEmpty(pendingEntries)) {
                return Collections.emptyMap();
            }

            // 2. 认领到当前消费者：认领时再次校验空闲时长，避免与其他节点重复认领
            StreamMessageId[] ids = pendingEntries.stream().map(PendingEntry::getId).toArray(StreamMessageId[]::new);
            return taskStream.claim(RedisKeyConstants.SESSION_TASK_GROUP, consumer, minIdle.toMillis(), TimeUnit.MILLISECONDS, ids);
        } catch (Exception e) {
            log.warn("[reclaimTasks][会话任务认领失败]", e);
            return Collections.emptyMap();
        }
    }

    /**
     * 消费单条新任务
     */
    void handleTask(StreamMessageId recordId, Map<String, String> fields) {
        handleTask(recordId, fields, false);
    }

    /**
     * 消费任务：执行锁保护生成与回填；已完成的任务直接确认，中断的任务保留部分内容并标记失败
     */
    void handleTask(StreamMessageId recordId, Map<String, String> fields, boolean reclaimed) {
        // 1. 解析任务：没有消息编号的异常记录，直接确认丢弃
        Long messageId = Convert.toLong(fields.get(FIELD_MESSAGE_ID));
        if (messageId == null) {
            ackTask(recordId);
            return;
        }
        // 2. 看门狗为长任务自动续期；认领到在途任务时跳过，不确认，交由原 worker 完成
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return;
        }
        long workerThreadId = Thread.currentThread().getId();
        try {
            Long tenantId = Convert.toLong(fields.get(FIELD_TENANT_ID));
            TenantUtils.execute(tenantId, () -> executeTask(recordId, fields, messageId, lock, workerThreadId, reclaimed));
        } catch (Exception e) {
            // Redis 或回填失败时保留 pending，后续接管不会重新生成
            log.error("[handleTask][助手消息({}) 处理失败]", messageId, e);
        } finally {
            resultExpireTimes.remove(messageId);
            try {
                if (lock.isHeldByThread(workerThreadId)) {
                    lock.unlock();
                }
            } catch (Exception e) {
                log.warn("[handleTask][助手消息({}) 执行锁释放失败]", messageId, e);
            }
        }
    }

    /**
     * 持有执行锁后处理任务：清理异常记录、补齐已完成任务、收尾中断任务，或执行新一轮生成
     */
    private void executeTask(StreamMessageId recordId, Map<String, String> fields, Long messageId,
                             RLock lock, long workerThreadId, boolean reclaimed) {
        // 1.1 查询助手消息，不存在或不是助手角色时确认丢弃
        AiSessionMessageDO message = sessionMessageService.getSessionMessage(messageId);
        if (message == null || !AiSessionMessageRoleEnum.isAssistant(message.getRole())) {
            checkTaskLock(lock, workerThreadId);
            ackTask(recordId);
            return;
        }
        // 1.2 回填成功后 XACK 可能失败，补齐缺失终态后确认，不再调用模型
        if (!AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            completeTaskResult(message, lock, workerThreadId);
            checkTaskLock(lock, workerThreadId);
            ackTask(recordId);
            return;
        }
        // 1.3 接管任务不重跑，保留结果流中的部分输出；新任务已有结果时同样按中断处理
        Long sessionId = Convert.toLong(fields.get(FIELD_SESSION_ID));
        if (reclaimed || getResultStream(messageId).isExists()) {
            interruptTask(messageId, sessionId, lock, workerThreadId);
            // 确认任务；以上任一步失败时保留 pending，交由后续接管收尾
            checkTaskLock(lock, workerThreadId);
            ackTask(recordId);
            return;
        }

        // 2. 解析任务字段
        Long agentId = Convert.toLong(fields.get(FIELD_AGENT_ID));
        String content = fields.get(FIELD_CONTENT);
        boolean webSearch = Boolean.parseBoolean(fields.get(FIELD_WEB_SEARCH));
        List<String> attachmentUrls = StrUtil.isNotBlank(fields.get(FIELD_ATTACHMENT_URLS))
                ? JsonUtils.parseArray(fields.get(FIELD_ATTACHMENT_URLS), String.class) : Collections.emptyList();
        String reasoningLevel = fields.get(FIELD_REASONING_LEVEL);

        // 3. 登记运行上下文，供停止时中断生成线程
        RunContext context = new RunContext(Thread.currentThread());
        registerRunContext(messageId, context);
        // 增量回调可能在模型线程执行，因此按 worker 线程编号校验锁归属；停止后不再写入增量
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer((event, data) -> {
            synchronized (context) {
                context.checkActive();
                checkTaskLock(lock, workerThreadId);
                appendResult(messageId, event, JsonUtils.toJsonString(data));
            }
        });
        GenerateResult result = new GenerateResult();

        // 4. 标记生成开始，再调用模型
        Exception failure = null;
        String stopNotice;
        try {
            // 4.1 节点已停机，或排队期间已被停止时，不再调用模型
            context.checkActive();
            if (getStopBucket(messageId).isExists()) {
                context.cancel(TERMINATED_NOTICE);
            }
            context.checkActive();
            // 4.2 标记生成已开始；长思考没有增量时，续传也不会误判结果流丢失
            checkTaskLock(lock, workerThreadId);
            appendResult(messageId, AiSessionStreamEventEnum.PING.getEvent(), EMPTY_DATA);
            generate(context, buffer, result, messageId, agentId, sessionId, content, webSearch,
                    attachmentUrls, reasoningLevel);
        } catch (Exception e) {
            failure = e;
        } finally {
            // 4.3 结束上下文并清除中断标志，之后的停止不再生效；冻结缓冲，仍在执行的工具改为结果未知
            stopNotice = context.finish();
            runContexts.remove(messageId, context);
            buffer.freeze();
        }

        // 5. 判定终态：停止、失败、成功
        Integer status;
        String errorNotice = null;
        if (stopNotice != null) {
            // 5.1 停止：保留已生成的内容；人工停止为「已停止」，节点停机中断为「失败」并另写 error
            log.info("[executeTask][助手消息({}) 生成已停止：{}]", messageId, stopNotice);
            boolean terminated = TERMINATED_NOTICE.equals(stopNotice);
            status = terminated ? AiSessionMessageStatusEnum.STOPPED.getStatus() : AiSessionMessageStatusEnum.FAILED.getStatus();
            errorNotice = terminated ? null : stopNotice;
        } else if (failure != null) {
            // 5.2 失败：失去锁的旧 worker 不得再写结果、终态或 XACK，留给新持有者处理
            if (!lock.isHeldByThread(workerThreadId)) {
                return;
            }
            log.warn("[executeTask][助手消息({}) 生成失败]", messageId, failure);
            status = AiSessionMessageStatusEnum.FAILED.getStatus();
            errorNotice = FAILED_NOTICE;
        } else {
            // 5.3 成功：回填完整结果
            status = AiSessionMessageStatusEnum.SUCCESS.getStatus();
        }
        // 6. 统一收尾后确认任务；失败时由后续接管清理，不能在 finally 中无条件确认
        finishMessage(messageId, sessionId, buffer, result, status, errorNotice, lock, workerThreadId);
        checkTaskLock(lock, workerThreadId);
        ackTask(recordId);
    }

    /**
     * 收尾中断的任务：按结果流还原部分结果并标记失败，再写入 error、done
     */
    private void interruptTask(Long messageId, Long sessionId, RLock lock, long ownerThreadId) {
        finishMessage(messageId, sessionId, readPartialResult(messageId), null,
                AiSessionMessageStatusEnum.FAILED.getStatus(), INTERRUPTED_MESSAGE, lock, ownerThreadId);
    }

    /**
     * 助手消息的统一收尾：先回填终态，再下发 error（可选）、done；生成结束、停止、失败、中断接管都经由这里
     *
     * 每次写入前校验执行权，失去执行权的旧持有者不再改动消息或结果流；回填先于 done，保证前端收到 done 后能读到完整消息
     *
     * @param buffer      内容分块缓冲
     * @param result      生成结果；没有调用模型（中断接管）时为空
     * @param status      终态
     * @param errorNotice 错误提示，为空时不下发 error
     */
    private void finishMessage(Long messageId, Long sessionId, AiSessionMessagePartBuffer buffer, GenerateResult result,
                               Integer status, String errorNotice, RLock lock, long ownerThreadId) {
        checkTaskLock(lock, ownerThreadId);
        saveAssistantMessage(messageId, sessionId, buffer, result, status);
        if (errorNotice != null) {
            checkTaskLock(lock, ownerThreadId);
            appendError(messageId, errorNotice);
        }
        checkTaskLock(lock, ownerThreadId);
        appendDone(messageId, status);
    }

    /**
     * 已回填任务的终态补偿：只补齐缺失的 error/done，不再次生成或回填消息
     *
     * 数据库回填与结果流写入不是同一事务，worker 可能在两者之间退出。
     */
    private void completeTaskResult(AiSessionMessageDO message, RLock lock, long workerThreadId) {
        // 1. 只查询最后一条事件，已有 done 则无需再补写
        Map<StreamMessageId, Map<String, String>> last = getResultStream(message.getId())
                .rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1));
        String lastType = last.isEmpty() ? null : CollUtil.getFirst(last.values()).get(FIELD_TYPE);
        if (AiSessionStreamEventEnum.DONE.getEvent().equals(lastType)) {
            return;
        }
        // 2. 失败消息缺少 error 时补写；已停止只写 done，末尾已有 error 时不重复写入
        if (AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())
                && !AiSessionStreamEventEnum.ERROR.getEvent().equals(lastType)) {
            checkTaskLock(lock, workerThreadId);
            appendError(message.getId(), INTERRUPTED_MESSAGE);
        }
        // 3. 补写 done，使续传连接能够结束；调用方在补齐后再确认任务
        checkTaskLock(lock, workerThreadId);
        appendDone(message.getId(), message.getStatus());
    }

    /**
     * 校验执行锁仍属于原 worker；增量回调可能在模型线程执行，因此不能使用当前回调线程编号
     *
     * 失去执行权时抛出异常，中止旧 worker 的后续写入，由新持有者收尾。
     */
    private static void checkTaskLock(RLock lock, long workerThreadId) {
        if (!lock.isHeldByThread(workerThreadId)) {
            throw new IllegalStateException("生成任务执行权已失效");
        }
    }

    /**
     * 按结果流顺序还原中断任务的内容分块与引用，忽略心跳、错误提示及结束事件
     */
    private AiSessionMessagePartBuffer readPartialResult(Long messageId) {
        List<Map.Entry<String, String>> events = new ArrayList<>();
        // 读取完整结果流，按条目编号升序还原
        getResultStream(messageId).range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))
                .values().forEach(fields -> events.add(new AbstractMap.SimpleEntry<>(
                        fields.get(FIELD_TYPE), fields.get(FIELD_DATA))));
        return AiSessionMessagePartBuffer.replay(events);
    }

    private void ackTask(StreamMessageId recordId) {
        getTaskStream().ack(RedisKeyConstants.SESSION_TASK_GROUP, recordId);
    }

    // ==================== 生成编排 ====================

    /**
     * 执行一次生成：校验 Agent 与模型 → 装配历史、长期记忆、工具 → 流式会话 → 记录用量与请求日志
     *
     * @param context   运行上下文
     * @param buffer    内容分块缓冲
     * @param result    生成结果，失败、停止时保留已知的模型与用量
     * @param messageId 助手消息编号
     * @param agentId   Agent 编号
     * @param sessionId 会话编号
     * @param content   用户提问内容
     * @param webSearch 本轮是否提供联网搜索
     * @param attachmentUrls 本轮附件地址数组
     * @param reasoningLevel 本轮思考档位
     */
    private void generate(RunContext context, AiSessionMessagePartBuffer buffer, GenerateResult result,
                          Long messageId, Long agentId, Long sessionId, String content, boolean webSearch,
                          List<String> attachmentUrls, String reasoningLevel) {
        // 1.1 生成可能发生在其他节点，重新校验会话存在、Agent 对会话用户仍可用（开启，且公开或本人创建）
        AiSessionDO session = sessionService.getSession(sessionId);
        if (session == null) {
            throw new IllegalStateException("会话(" + sessionId + ") 不存在");
        }
        AiAgentDO agent = agentService.validateAgentUsable(agentId, session.getUserId());
        // 1.2 模型：会话改选的模型优先，否则使用 Agent 的默认供应商与模型；均需开启且为对话模型
        AiModelDO model = session.getModelId() != null ? modelService.validateChatModel(null, session.getModelId())
                : modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        result.setModelId(model.getId()).setModel(model.getModel());

        // 2. 系统指令：未配置时使用默认引导文案；开启长期记忆时，合入用户在该 Agent 下的记忆
        String systemPrompt = StrUtil.isNotBlank(agent.getSystemPrompt()) ? agent.getSystemPrompt().trim()
                : StrUtil.replace(aiProperties.getSession().getDefaultSystemPrompt(),
                YudaoAiProperties.Session.AGENT_NAME_PLACEHOLDER, agent.getName());
        systemPrompt = injectMemory(agent, session, systemPrompt);

        // 3. 工具：各提供方按 Agent 绑定与会话用户返回工具，并追加系统指令片段；单个提供方失败时跳过
        AiToolContext toolContext = AiToolContext.builder().tenantId(TenantContextHolder.getTenantId())
                .userId(session.getUserId()).agent(agent).sessionId(sessionId).messageId(messageId)
                .webSearch(webSearch && Boolean.TRUE.equals(agent.getWebSearchEnabled()))
                .refCollector(buffer).build();
        List<ToolCallback> toolCallbacks = new ArrayList<>();
        StringBuilder systemPromptBuilder = new StringBuilder(systemPrompt);
        for (AiToolProvider toolProvider : toolProviders) {
            try {
                List<ToolCallback> providerCallbacks = toolProvider.getToolCallbacks(toolContext);
                if (CollUtil.isEmpty(providerCallbacks)) {
                    continue;
                }
                toolCallbacks.addAll(providerCallbacks);
                String providerPrompt = toolProvider.getSystemPrompt(toolContext, providerCallbacks);
                if (StrUtil.isNotBlank(providerPrompt)) {
                    systemPromptBuilder.append("\n\n").append(providerPrompt);
                }
            } catch (Exception e) {
                log.warn("[generate][Agent({}) 工具提供方({}) 装配失败，已跳过]", agentId,
                        toolProvider.getClass().getSimpleName(), e);
            }
        }
        toolCallbacks = AiToolCallbackRecorder.wrap(toolCallbacks, buffer, toolContext,
                aiProperties.getSession().getTool().getMaxCallsPerReply(), toolContext.getToolTitles());
<<<<<<< HEAD

        // 4. 消息：系统指令 + 按 Token 预算截取的历史 + 当前提问
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(systemPromptBuilder.toString()));
        messages.addAll(buildHistoryMessages(sessionId, messageId));
        messages.add(buildUserMessage(content, attachmentUrls));
        UserMessage attachmentMessage = buildAttachmentUserMessage(attachmentUrls);
        if (attachmentMessage != null) {
            messages.add(attachmentMessage);
        }

        // 5. 构建 Prompt：思考参数随本次请求的 ChatOptions 发送；供应商请求 Header 的 {session} 占位符替换为会话编号
=======
        // 3.4 续接：先执行用户已允许的工具，结果写回原确认，由下面的上下文视图按原 tool call 回放给模型
        if (continuation) {
            executeApprovedTool(context, messageId, sessionId, originalUserMessage, toolCallbacks, toolContext,
                    lock, workerThreadId);
        }

        // 4.1 当前提问：先于上下文视图构建，它和系统指令、工具定义一起占用模型的输入上限。
        // 续接时没有当前提问：原提问与带回答的 tool call 都在会话历史的末尾（最新一轮），由上下文视图还原
        // Hook：模型执行前，可以改写系统指令
        SystemMessage systemMessage = new SystemMessage(hookChain.beforeModel(systemPromptBuilder.toString(), content));
        boolean historyOnly = continuation || modelOnly;
        UserMessage userMessage = historyOnly ? null : buildUserMessage(content, attachmentUrls);
        UserMessage attachmentMessage = historyOnly ? null : buildAttachmentUserMessage(attachmentUrls);
        // 4.2 上下文视图：最新摘要 + 覆盖边界之后的原文。主动压缩在首个对话请求之前，达到阈值才尝试；
        // 同一轮合计最多发起一次摘要调用，由运行上下文记录：没有真正发起调用的不算（没有进入压缩阶段、调用前的准备失败），之后仍可补救
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        boolean compactionEnabled = Boolean.TRUE.equals(aiProperties.getSession().getCompaction().getEnabled())
                && agent.getCompactionEnabled();
        // 本轮的输出预留：对话请求的最大 Token 数。上下文窗口是输入、输出共用的，输入预算要把它扣掉
        Integer maxTokens = resolveMaxTokens(agent, model);
        long noticeChars = noticeMessage != null ? StrUtil.length(noticeMessage.getText()) : 0;
        AiSessionCompactor.View view = sessionCompactor.loadView(sessionId, messageId, model, maxTokens,
                getPromptOverheadChars(systemMessage, userMessage, attachmentMessage, toolCallbacks, toolContext) + noticeChars);
        view.setCompactionConfig(agent.getCompactionConfig());
        // 4.3 续接：从本轮的原提问恢复附件，回放时替换历史里的原提问（最近一轮始终在视图里，即视图中最后一条 user 消息），见 buildPrompt。
        // 原提问的正文已按历史计入视图，这里只把附件正文计入固定占用，按已有算法重算历史预算；压缩后重读视图沿用这个预算
        if (continuation) {
            if (originalUserMessage != null && CollUtil.isNotEmpty(originalUserMessage.getAttachmentUrls())) {
                userMessage = buildUserMessage(AiSessionUtils.getText(originalUserMessage.getParts()),
                        originalUserMessage.getAttachmentUrls());
                attachmentMessage = buildAttachmentUserMessage(originalUserMessage.getAttachmentUrls());
                view.setHistoryMaxTokens(sessionCompactor.resolveHistoryMaxTokens(model, maxTokens,
                        getPromptOverheadChars(systemMessage, null, attachmentMessage, toolCallbacks, toolContext) + noticeChars));
            }
        }
        // 本轮的固定占用已经超过模型的输入上限：没有历史也发不出去，不调用摘要与对话模型，直接以“上下文过长”结束
        if (sessionCompactor.isPromptTooLong(view)) {
            throw new ContextTooLongException(null);
        }
        if (compactionEnabled && sessionCompactor.isCompactionRequired(view)) {
            AiSessionCompactor.Plan plan = sessionCompactor.plan(view);
            if (plan != null) {
                view = ObjUtil.defaultIfNull(compact(context, lock, workerThreadId, messageId, session, agent, model,
                        view, plan, AiSessionCompactionTriggerEnum.AUTO), view);
            }
        }
        // 不丢弃旧轮：视图超出实际模型的输入预算时，本轮以“上下文过长”结束
        if (sessionCompactor.isContextTooLong(view)) {
            throw new ContextTooLongException(null);
        }

        // 5. 模型参数：思考参数随本次请求的 ChatOptions 发送；供应商请求 Header 的 {session} 占位符替换为会话编号
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        Map<String, Object> reasoningOptions = resolveReasoningOptions(model, reasoningLevel);
        ChatModel chatModel = modelService.getChatModel(model.getId(), sessionId);
        Map<String, Object> toolContextMap = new HashMap<>();
        toolContextMap.put(AiToolContext.TOOL_CONTEXT_KEY, toolContext);
        toolContextMap.put(AiChatUtils.TOOL_CONTEXT_TENANT_ID, toolContext.getTenantId());
        ChatOptions chatOptions = AiChatUtils.buildChatOptions(AiPlatformEnum.validatePlatform(model.getPlatform()),
                model.getModel(), ObjUtil.defaultIfNull(agent.getTemperature(), model.getTemperature()),
                ObjUtil.defaultIfNull(agent.getMaxTokens(), model.getMaxTokens()),
                toolCallbacks, CollUtil.isNotEmpty(toolCallbacks) ? toolContextMap : null,
                CollUtil.anyMatch(messages, message -> message instanceof UserMessage
                        && CollUtil.isNotEmpty(((UserMessage) message).getMedia())), reasoningOptions);
        Prompt prompt = new Prompt(messages, chatOptions);

<<<<<<< HEAD
        // 6. 流式会话：一次生成写一行请求日志，biz_id 指向助手消息，并记录 Agent 与会话维度。
        // 用量、响应元数据由 Advisor 在 ChatClient 内按每一轮原生模型调用采集；这里拿到的 chunk 已被工具调用改写为累计用量，只用于正文
=======
        // 6. 流式会话。首个对话请求被供应商明确拒为输入超窗时，补救压缩一次，并在同一占位上重发一次
        try {
            streamChat(context, buffer, result, toolContext, messageId, agentId, session, model, chatModel,
                    buildPrompt(systemMessage, view, noticeMessage, userMessage, attachmentMessage, continuation,
                            responsesReplayModelId, chatOptions));
        } catch (RuntimeException e) {
            // 6.1 只按平台的精确错误码识别，不根据状态码、错误文案或 finish_reason 推断
            if (context.isStopped() || !AiChatUtils.isContextLengthExceeded(platform, e)) {
                throw e;
            }
            // 6.2 补救条件：还没有正文、思考增量，也没有执行过工具；开关开启；本轮还没用过摘要机会；有可压缩的完整前缀
            AiSessionCompactor.Plan plan = compactionEnabled && !context.isSummaryAttempted() && CollUtil.isEmpty(buffer.getParts())
                    ? sessionCompactor.plan(view) : null;
            AiSessionCompactor.View compactedView = plan != null ? compact(context, lock, workerThreadId, messageId,
                    session, agent, model, view, plan, AiSessionCompactionTriggerEnum.REACTIVE) : null;
            // 6.3 没有补救，或视图没有缩短：以“上下文过长”结束，不重发
            if (compactedView == null || compactedView.getTokens() >= view.getTokens()
                    || sessionCompactor.isContextTooLong(compactedView)) {
                throw new ContextTooLongException(e);
            }
            // 6.4 复用同一占位、模型与供应商，重发一次，不再压缩；
            // 仍被明确拒为输入超窗时以“上下文过长”结束，其他错误按原失败收尾
            log.info("[generate][助手消息({}) 首个请求被拒为输入超窗，已补救压缩并重发]", messageId);
            try {
                streamChat(context, buffer, result, toolContext, messageId, agentId, session, model, chatModel,
                        buildPrompt(systemMessage, compactedView, noticeMessage, userMessage, attachmentMessage, continuation,
                                responsesReplayModelId, chatOptions));
            } catch (RuntimeException retryException) {
                if (!context.isStopped() && AiChatUtils.isContextLengthExceeded(platform, retryException)) {
                    throw new ContextTooLongException(retryException);
                }
                throw retryException;
            }
        }

        // 6.5 Hook：模型执行后，传入本条回复的正文；正文已流式下发，这里只读
        hookChain.afterModel(AiSessionUtils.getText(buffer.getParts()));

        // 7. 下发用量与实际模型
        context.checkActive();
        appendResult(messageId, AiSessionStreamEventEnum.USAGE.getEvent(), JsonUtils.toJsonString(result.toUsage()));
    }

    /**
     * 读取已结束的后台子 Agent 结果，并登记为 notice 分块；已冻结（已停止）时不读取，结果保留到之后的轮次
     *
     * 读取时通知已落到消息的分块：之后下发失败、执行权失效时，回填与中断收尾会合入，不会丢失
     */
    private List<AiSessionMessageDO.Notice> consumeNotices(AiSessionMessagePartBuffer buffer, Long sessionId, Long messageId) {
        if (buffer.isFrozen()) {
            return Collections.emptyList();
        }
        List<AiSessionMessageDO.Notice> notices = sessionService.consumeSubAgentNoticeList(sessionId, messageId);
        notices.forEach(buffer::addNotice);
        return notices;
    }

    /**
     * 工具调用之间读取后台子 Agent 的结果：工具线程没有租户上下文，按本轮的租户执行；读取失败时只记录日志，不影响本轮
     *
     * @return 通知消息；没有时返回 null
     */
    private Message pollNotices(AiSessionMessagePartBuffer buffer, Long sessionId, Long messageId, Long tenantId) {
        try {
            return TenantUtils.execute(tenantId, () -> AiSubAgentUtils.buildNoticeMessage(
                    consumeNotices(buffer, sessionId, messageId)));
        } catch (Exception e) {
            log.warn("[pollNotices][会话({}) 读取后台子 Agent 结果失败]", sessionId, e);
            return null;
        }
    }

    /**
     * 本轮回复的最大 Token 数：Agent 配置优先，但不超过本轮实际模型的输出上限（会话改选模型后，Agent 的配置可能比新模型的上限大）
     */
    private static Integer resolveMaxTokens(AiAgentDO agent, AiModelDO model) {
        // 历史数据里模型的上限可能是 0：按没有配置处理，不拿它覆盖 Agent 的配置
        Integer modelMaxOutputTokens = model.getMaxOutputTokens() != null && model.getMaxOutputTokens() > 0
                ? model.getMaxOutputTokens() : null;
        if (agent.getMaxTokens() == null || modelMaxOutputTokens == null) {
            return ObjUtil.defaultIfNull(agent.getMaxTokens(), modelMaxOutputTokens);
        }
        return Math.min(agent.getMaxTokens(), modelMaxOutputTokens);
    }

    /**
     * 本轮固定占用模型输入的字符数：系统指令、当前提问、附件正文、工具定义；图片等媒体无法按字符估算，不计入
     */
    private static long getPromptOverheadChars(SystemMessage systemMessage, UserMessage userMessage, UserMessage attachmentMessage,
                                               List<ToolCallback> toolCallbacks, AiToolContext toolContext) {
        // 1. 系统指令、当前提问：续接时没有当前提问
        long chars = StrUtil.length(systemMessage.getText()) + (userMessage != null ? StrUtil.length(userMessage.getText()) : 0);
        // 2. 附件正文：没有附件时为空
        if (attachmentMessage != null) {
            chars += StrUtil.length(attachmentMessage.getText());
        }
        // 3. 工具定义：名称、描述、入参结构都会随请求发给模型；延迟加载的工具不随请求发送，改为计入检索工具
        boolean deferred = false;
        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition definition = toolCallback.getToolDefinition();
            if (toolContext.getDeferredToolNames().contains(definition.name())) {
                deferred = true;
                continue;
            }
            chars += getToolDefinitionChars(definition);
        }
        if (deferred) {
            chars += getToolDefinitionChars(AiMcpToolSearchAdvisor.TOOL_SEARCH_DEFINITION);
        }
        return chars;
    }

    private static long getToolDefinitionChars(ToolDefinition definition) {
        return StrUtil.length(definition.name()) + StrUtil.length(definition.description()) + StrUtil.length(definition.inputSchema());
    }

    /**
     * 构建 Prompt：系统指令 + 上下文视图（摘要、原文） + 后台子 Agent 通知 + 当前提问（只加一次） + 附件
     *
     * 续接时没有当前提问：userMessage 是恢复了附件的本轮原提问，替换历史里的原提问（视图中最后一条 user 消息，之后只有助手消息），
     * 附件消息紧随其后，都在原 tool call 与工具结果之前；原提问没有附件时为空，历史原样回放。
     * 通知排在历史之后：续接时在原 tool call 与工具结果之后，先接上原工具结果；新一轮时在当前提问之前；续轮时只有通知
     */
    private Prompt buildPrompt(SystemMessage systemMessage, AiSessionCompactor.View view, UserMessage noticeMessage,
                               UserMessage userMessage, UserMessage attachmentMessage, boolean continuation,
                               Long responsesReplayModelId, ChatOptions chatOptions) {
        List<Message> messages = new ArrayList<>();
        messages.add(systemMessage);
        messages.addAll(sessionCompactor.buildHistoryMessages(view, responsesReplayModelId));
        // 1. 续接：在原位置替换原提问，附件紧随其后；通知追加在最后
        if (continuation) {
            int index = getLastUserMessageIndex(messages);
            if (userMessage != null && index > 0) {
                messages.set(index, userMessage);
                if (attachmentMessage != null) {
                    messages.add(index + 1, attachmentMessage);
                }
            }
            if (noticeMessage != null) {
                messages.add(noticeMessage);
            }
            return new Prompt(messages, chatOptions);
        }
        // 2. 新一轮：通知、当前提问、附件追加在最后
        if (noticeMessage != null) {
            messages.add(noticeMessage);
        }
        if (userMessage != null) {
            messages.add(userMessage);
        }
        if (attachmentMessage != null) {
            messages.add(attachmentMessage);
        }
        return new Prompt(messages, chatOptions);
    }

    /**
     * 获得消息列表中最后一条 user 消息的下标：工具结果、回放的后台子 Agent 通知不是用户提问；没有时返回 -1
     */
    private static int getLastUserMessageIndex(List<Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage && !AiSubAgentUtils.isNoticeMessage(messages.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 流式会话一次：每次对话请求写一行请求日志，biz_id 指向助手消息，并记录 Agent 与会话维度；助手消息记录最近一次的请求编号。
     * 用量、响应元数据由 Advisor 在 ChatClient 内按每一轮原生模型调用采集；这里拿到的 chunk 已被工具调用改写为累计用量，只用于正文
     *
     * 工具循环显式使用 ToolCallingAdvisor（与 ChatClient 自动注册的默认配置一致），换用 {@link AiToolCallCaptureManager}
     * 在执行每批工具之前记录模型的原始调用；InterruptAdvisor 位于工具循环之内，ask_question 登记提问后，
     * 在下一次模型请求之前抛出 {@link TurnInterruptedException} 结束本轮，按成功收尾
     */
    private void streamChat(RunContext context, AiSessionMessagePartBuffer buffer, GenerateResult result,
                            AiToolContext toolContext, Long messageId, Long agentId, AiSessionDO session, AiModelDO model,
                            ChatModel chatModel, Prompt prompt) {
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        String requestId = IdUtil.fastSimpleUUID();
        result.setRequestId(requestId);
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(requestId, session.getUserId(),
                AiRequestLogBizTypeEnum.CHAT, messageId, model).setAgentId(agentId).setSessionId(sessionId);
        AiRequestLogAdvisor requestLogAdvisor = new AiRequestLogAdvisor(requestLogService, requestLog);
<<<<<<< HEAD
=======
        ToolCallingAdvisor toolCallingAdvisor = buildToolCallingAdvisor(buffer, toolContext, chatModel, prompt);
        InterruptAdvisor interruptAdvisor = InterruptAdvisor.builder().interruptSignal(toolContext::isAskPending).build();
        // 工具选择策略：位于工具循环之内，每次模型请求之前按 Agent 的配置设置 tool_choice
        AiToolChoiceAdvisor toolChoiceAdvisor = new AiToolChoiceAdvisor(toolContext);
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        AiRequestLogStatusEnum logStatus = AiRequestLogStatusEnum.FAIL;
        Throwable logError = null;
        try {
            context.checkActive();
            for (ChatResponse chunk : ChatClient.create(chatModel).prompt(prompt).advisors(requestLogAdvisor)
                    .stream().chatResponse().toIterable()) {
                // 停止后不再写入增量：已收到停止时，当前分块不追加到消息
                context.checkActive();
                buffer.appendDelta(AiSessionMessagePartTypeEnum.REASONING.getType(),
                        AiChatUtils.getChatResponseReasoningContent(chunk));
                buffer.appendDelta(AiSessionMessagePartTypeEnum.TEXT.getType(), AiChatUtils.getChatResponseContent(chunk));
            }
            logStatus = AiRequestLogStatusEnum.SUCCESS;
        } catch (CancellationException e) {
            logStatus = AiRequestLogStatusEnum.CANCEL;
            throw e;
        } catch (RuntimeException e) {
            // 停止时中断模型线程，异常类型不确定，按运行上下文判定
            if (context.isStopped()) {
                logStatus = AiRequestLogStatusEnum.CANCEL;
            } else {
                logError = e;
            }
            throw e;
        } finally {
            // 先关闭采集：停止时上游可能仍在 Reactor 线程返回 chunk，关闭后不再写入；同锁保证已采集的用量在 worker 线程可见
            requestLogAdvisor.close();
            result.setInputTokens(requestLog.getInputTokens()).setOutputTokens(requestLog.getOutputTokens())
                    .setTotalTokens(requestLog.getTotalTokens());
            createRequestLogAsync(requestLog, logStatus, logError);
        }

<<<<<<< HEAD
        // 7. 下发用量与实际模型
=======
    /**
     * 构建本次流式会话唯一的工具循环：工具执行都委托 {@link AiToolCallCaptureManager}，记录原始调用供提问续接；
     * OpenAI 官方 Responses 路由同时记录输出项与工具结果，供 ask_question 保存、回答后续接回放
     *
     * 普通工具与延迟加载工具的选择见 {@link AiMcpToolSearchAdvisor#buildToolCallingAdvisor}：
     * 有延迟加载的工具时，检索工具与其它工具一样经 {@link AiToolCallbackRecorder} 包装；没有时与 ChatClient 自动注册的默认工具循环一致
     */
    private ToolCallingAdvisor buildToolCallingAdvisor(AiSessionMessagePartBuffer buffer, AiToolContext toolContext,
                                                       ChatModel chatModel, Prompt prompt) {
        Set<String> deferredToolNames = toolContext.getDeferredToolNames();
        List<ToolCallback> toolCallbacks = prompt.getOptions() instanceof ToolCallingChatOptions
                ? CollUtil.emptyIfNull(((ToolCallingChatOptions) prompt.getOptions()).getToolCallbacks()) : Collections.emptyList();
        AiToolCallCaptureManager toolCallingManager = new AiToolCallCaptureManager(
                AiMcpToolSearchAdvisor.buildToolCallingManager(toolCallbacks, deferredToolNames), toolContext,
                chatModel instanceof OpenAiResponsesDelegateChatModel);
        return AiMcpToolSearchAdvisor.buildToolCallingAdvisor(toolCallingManager, null, deferredToolNames,
                callback -> AiToolCallbackRecorder.wrap(Collections.singletonList(callback), buffer, toolContext,
                        aiProperties.getSession().getTool().getMaxCallsPerReply(), toolContext.getToolTitles()).get(0));
    }

    // ==================== 上下文压缩 ====================

    /**
     * 同步压缩上下文：进入压缩阶段 → started → 生成摘要并落库 → 离开压缩阶段 → finished
     *
     * 1. 压缩阶段与停止意图共用一个键、先到先得：停止意图先到时不压缩，按已停止收尾；进入之后收到的用户停止不打断摘要，
     *    记在压缩阶段标记上，压缩结束后先发 finished、再按已停止收尾，不再发起对话请求。
     *    没有写入自己的压缩阶段标记时（键上是其他执行方残留的标记，或多次竞争都没有写入）不压缩：不发 started、不生成摘要
     * 2. 没有压缩、摘要失败（含超时、落库校验不过）时不落摘要，由调用方按原视图继续或以“上下文过长”结束
     * 3. started 写入失败时按结果流写入失败处理：直接抛出，不调用摘要模型，也不发 finished。
     *    发出过 started 的，正常收尾时都会发一次 finished；只有摘要成功落库时才带摘要消息编号。
     *    节点停机、执行权失效这类强制中断不保证 finished 能发出，沿用现有的回合终态处理
     * 4. 释放压缩阶段标记与写入 finished 在同一把运行上下文锁内：压缩期间记录的停止、标记释放后才写入的停止，
     *    都要等 finished 写入之后才生效，不会吞掉 finished；之后照常按已停止收尾
     * 5. 真正发起摘要模型调用才算用掉本轮的摘要机会：没有进入压缩阶段，或调用之前的准备就失败时，本轮仍可以再尝试一次
     *
     * @param view    压缩前的上下文视图
     * @param plan    覆盖范围
     * @param trigger 触发方式
     * @return 压缩后的上下文视图；没有落下摘要时返回 null
     */
    private AiSessionCompactor.View compact(RunContext context, RLock lock, long workerThreadId, Long messageId,
                                            AiSessionDO session, AiAgentDO agent, AiModelDO model,
                                            AiSessionCompactor.View view, AiSessionCompactor.Plan plan,
                                            AiSessionCompactionTriggerEnum trigger) {
        // 1. 进入压缩阶段：停止意图先到时不压缩；没有写入自己的标记时也不压缩
        Runnable executionChecker = () -> {
            synchronized (context) {
                context.checkActive();
                checkTaskLock(lock, workerThreadId);
            }
        };
        executionChecker.run();
        RBucket<String> stopBucket = getStopBucket(messageId);
        String phaseValue = enterCompactionPhase(context, messageId, stopBucket);
        if (phaseValue == null) {
            log.warn("[compact][助手消息({}) 未能进入压缩阶段，本次不压缩]", messageId);
            return null;
        }

        AiSessionMessageDO summary = null;
        boolean released = false;
        try {
            // 2. started：写入失败时直接抛出，不调用摘要模型、不发 finished
            appendCompaction(context, lock, workerThreadId, messageId, COMPACTION_STATUS_STARTED, null);

            // 3. 生成摘要并落库：调用模型前、落库前都会校验执行权，失去执行权的旧 worker 不落摘要。
            // 真正发起摘要模型调用时才记为用掉本轮的摘要机会；之前的准备（例如取模型客户端）失败时不算，本轮仍可补救
            try {
                summary = sessionCompactor.compact(session, agent, model, messageId, view, plan, trigger, executionChecker,
                        context::markSummaryAttempted);
            } catch (CancellationException e) {
                throw e;
            } catch (Exception e) {
                log.warn("[compact][助手消息({}) 上下文压缩失败，本次不落摘要]", messageId, e);
            }

            // 4. 离开压缩阶段并写入 finished：两步在同一把运行上下文锁内，停止的取消排在 finished 之后。
            // finished 在摘要成功落库时带摘要消息编号；正文从消息列表读取，不走结果流。
            // 压缩期间收到过用户的停止：finished 写入之后再取消本轮。
            // 离开压缩阶段失败（Redis 异常）时无法确认有没有收到停止：直接抛出，本轮按失败收尾，不再发起对话请求
            synchronized (context) {
                boolean stopRequested = exitCompactionPhase(messageId, stopBucket, phaseValue);
                released = true;
                appendCompaction(context, lock, workerThreadId, messageId, COMPACTION_STATUS_FINISHED,
                        summary != null ? summary.getId() : null);
                if (stopRequested) {
                    context.cancel(TERMINATED_NOTICE);
                }
            }
        } finally {
            // 异常退出（started 写入失败、强制中断、离开压缩阶段失败）时再尝试释放一次标记，失败则等待过期
            if (!released) {
                try {
                    exitCompactionPhase(messageId, stopBucket, phaseValue);
                } catch (Exception e) {
                    log.warn("[compact][助手消息({}) 压缩阶段标记释放失败，等待过期]", messageId, e);
                }
            }
        }
        // 5. 压缩期间、或标记刚释放时收到的停止在这里生效：不再读取视图，也不发起对话请求。
        // 标记释放后才写入的停止意图，广播可能还没送达：这里直接读一次停止意图键
        if (isStopRequested(messageId)) {
            context.cancel(TERMINATED_NOTICE);
        }
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        context.checkActive();
        appendResult(messageId, AiSessionStreamEventEnum.USAGE.getEvent(), JsonUtils.toJsonString(result.toUsage()));
    }

    /**
     * 历史消息：按编号倒序取最近若干条，再按 Token 预算从最早的整轮开始丢弃
     *
     * 1. 跳过未完成的助手占位（如异常残留），避免把半截回复带入上下文
     * 2. 只回放正文分块，思考、工具过程不进入上下文
     * 3. 移除末尾的当前提问（本轮刚落库），由调用方另行追加
     */
    @SuppressWarnings("SequencedCollectionMethodCanBeUsed")
    private List<Message> buildHistoryMessages(Long sessionId, Long messageId) {
        // 1. 取最近的消息，升序还原为会话顺序
        YudaoAiProperties.Session.History history = aiProperties.getSession().getHistory();
        List<AiSessionMessageDO> recentMessages = new ArrayList<>(sessionMessageService.getSessionMessageListBySessionIdAndIdLessThan(
                sessionId, messageId, history.getMaxMessages()));
        recentMessages.sort(Comparator.comparing(AiSessionMessageDO::getId));
        recentMessages.removeIf(message -> AiSessionMessageRoleEnum.isAssistant(message.getRole())
                && AiSessionMessageStatusEnum.isGenerating(message.getStatus()));
        AiSessionMessageDO lastMessage = CollUtil.getLast(recentMessages);
        if (lastMessage != null && AiSessionMessageRoleEnum.isUser(lastMessage.getRole())) {
            recentMessages.remove(recentMessages.size() - 1);
        }

        // 2. 按 Token 预算倒序累计，超出后丢弃更早的消息；再从开头丢弃到第一条用户消息，保证整轮
        long budget = (long) history.getMaxTokens() * CHARS_PER_TOKEN;
        int start = recentMessages.size();
        for (int i = recentMessages.size() - 1; i >= 0; i--) {
            budget -= AiSessionUtils.getText(recentMessages.get(i).getParts()).length();
            if (budget < 0) {
                break;
            }
            start = i;
        }
        while (start < recentMessages.size() && !AiSessionMessageRoleEnum.isUser(recentMessages.get(start).getRole())) {
            start++;
        }

        // 3. 转换为模型消息
        List<Message> messages = new ArrayList<>();
        for (AiSessionMessageDO message : recentMessages.subList(start, recentMessages.size())) {
            String text = AiSessionUtils.getText(message.getParts());
            if (AiSessionMessageRoleEnum.isUser(message.getRole())) {
                messages.add(new UserMessage(text));
            } else if (StrUtil.isNotEmpty(text)) {
                messages.add(new AssistantMessage(text));
            }
        }
        return messages;
    }

    /**
     * 解析思考参数：模型未配置思考时为空；配置或档位有误时降级为不思考，保证对话可用
     *
     * 发送时已按 Agent 默认模型校验档位；会话切换模型后，档位可能不再适用，因此这里只降级不报错
     */
    private Map<String, Object> resolveReasoningOptions(AiModelDO model, String requestedLevel) {
        if (!AiReasoningUtils.isReasoningConfigured(model)) {
            return null;
        }
        try {
            AiPlatformEnum platform = modelService.validateReasoningPlatform(model);
            String level;
            try {
                level = AiReasoningUtils.resolveReasoningLevel(model, requestedLevel);
            } catch (Exception e) {
                level = AiReasoningUtils.resolveReasoningLevel(model, null);
            }
            AiReasoningUtils.validateReasoningRoute(platform, model);
            return AiReasoningUtils.getReasoningOptions(model, level);
        } catch (Exception e) {
            log.warn("[resolveReasoningOptions][模型({}) 思考参数无效，已降级为不思考]", model.getId(), e);
            return null;
        }
    }

    /**
     * 异步记录请求日志：写入失败由请求日志服务在后台记录
     *
     * 租户、用户取自请求日志的创建快照，独立于 worker 线程的上下文
     */
    private void createRequestLogAsync(AiRequestLogCreateReqDTO requestLog, AiRequestLogStatusEnum status, Throwable error) {
        requestLog.setStatus(status.getStatus()).setErrorMessage(error != null
                ? StrUtil.maxLength(StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()), 2000) : null);
        try {
            requestLogService.createRequestLogAsync(requestLog);
        } catch (TaskRejectedException ex) {
            log.error("[createRequestLogAsync][requestId({}) 请求日志任务被拒绝]", requestLog.getRequestId(), ex);
        }
    }

    /**
     * 构建当前提问：图片附件以 URL 作为 {@link Media} 与文本放在同一条消息，由供应商读取
     */
    private UserMessage buildUserMessage(String content, List<String> attachmentUrls) {
        List<Media> medias = new ArrayList<>();
        for (String url : CollUtil.emptyIfNull(attachmentUrls)) {
            if (isImageAttachment(url)) {
                medias.add(Media.builder()
                        .mimeType(MimeTypeUtils.parseMimeType(FileTypeUtils.getMineType(getAttachmentFileName(url))))
                        .data(URI.create(url))
                        .build());
            }
        }
        if (medias.isEmpty()) {
            return new UserMessage(content);
        }
        return UserMessage.builder().text(content).media(medias).build();
    }

    /**
     * 构建附件消息：非图片附件读取为文本，使用 Attachment 标签包裹；单个附件读取失败时跳过。图片只走 {@link Media}，不转为文本
     */
    private UserMessage buildAttachmentUserMessage(List<String> attachmentUrls) {
        if (CollUtil.isEmpty(attachmentUrls)) {
            return null;
        }
        StringBuilder attachments = new StringBuilder();
        for (String url : attachmentUrls) {
            if (isImageAttachment(url)) {
                continue;
            }
            String name = getAttachmentFileName(url);
            try {
                String content = AiDocumentUtils.readUrl(url);
                if (StrUtil.isNotEmpty(content)) {
                    attachments.append(attachments.length() == 0 ? "" : "\n\n")
                            .append("<Attachment name=\"").append(name).append("\">").append(content).append("</Attachment>");
                }
            } catch (Exception e) {
                log.error("[buildAttachmentUserMessage][读取附件({}) 发生异常]", name, e);
            }
        }
        if (attachments.length() == 0) {
            return null;
        }
        return new UserMessage(String.format(ATTACHMENT_USER_MESSAGE_TEMPLATE, attachments));
    }

    private static boolean isImageAttachment(String url) {
        return FileTypeUtils.isImage(FileTypeUtils.getMineType(getAttachmentFileName(url)));
    }

    /**
     * 获得附件文件名：先去掉签名 URL 的 query、fragment
     */
    private static String getAttachmentFileName(String url) {
        return FileNameUtil.getName(HttpUtils.removeUrlPathQueryAndFragment(url));
    }

    /**
     * 长期记忆注入
     *
     * 查询失败时降级为原系统指令，保证对话可用
     */
    private String injectMemory(AiAgentDO agent, AiSessionDO session, String systemPrompt) {
        if (!Boolean.TRUE.equals(agent.getMemoryEnabled())) {
            return systemPrompt;
        }
        try {
            return memoryTool.mergePrompt(systemPrompt, memoryTool.loadMemory(agent.getId(), session.getUserId()));
        } catch (Exception e) {
            log.warn("[injectMemory][Agent({}) 会话({}) 长期记忆注入失败，已降级跳过]", agent.getId(), session.getId(), e);
            return systemPrompt;
        }
    }

    /**
     * 回填助手消息（占位记录）的内容分块、引用、模型与用量、生成状态，并刷新会话活跃时间
     */
    private void saveAssistantMessage(Long messageId, Long sessionId, AiSessionMessagePartBuffer buffer,
                                      GenerateResult result, Integer status) {
        AiSessionMessageDO updateObj = new AiSessionMessageDO().setId(messageId)
                .setParts(buffer.getParts()).setChunkIds(buffer.getChunkIds()).setWebSearchPages(buffer.getWebPages())
                .setStatus(status);
        if (result != null) {
            updateObj.setModelId(result.getModelId()).setModel(result.getModel()).setRequestId(result.getRequestId())
                    .setInputTokens(result.getInputTokens()).setOutputTokens(result.getOutputTokens())
                    .setTotalTokens(result.getTotalTokens());
        }
        sessionMessageService.updateSessionMessage(updateObj);
        if (sessionId != null) {
            sessionService.touchSession(sessionId);
        }
    }

    // ==================== 结果流 ====================

    /**
     * 追加 error 事件
     */
    private void appendError(Long messageId, String message) {
        appendResult(messageId, AiSessionStreamEventEnum.ERROR.getEvent(), JsonUtils.toJsonString(message));
    }

    /**
     * 追加 done 事件
     */
    private void appendDone(Long messageId, Integer status) {
        appendResult(messageId, AiSessionStreamEventEnum.DONE.getEvent(),
                JsonUtils.toJsonString(MapUtil.of("status", status)));
    }

    /**
     * 追加结果流条目并续期 TTL：生成中按半个 TTL 节流续期；终态续期一次完整 TTL 并清理节流状态
     *
     * @param data JSON 文本
     */
    private void appendResult(Long messageId, String type, String data) {
        // 1. 追加结果流条目
        RStream<String, String> resultStream = getResultStream(messageId);
        resultStream.add(StreamAddArgs.entries(FIELD_TYPE, type, FIELD_DATA, StrUtil.blankToDefault(data, EMPTY_DATA)));

        // 2. 终态：续期一次完整 TTL，保证续传时间窗从结束时刻起算，并清理节流状态
        Duration ttl = Duration.ofSeconds(aiProperties.getSession().getStream().getTtlSeconds());
        if (AiSessionStreamEventEnum.isTerminal(type)) {
            resultStream.expire(ttl);
            resultExpireTimes.remove(messageId);
            return;
        }

        // 3. 生成中：距上次续期超过半个 TTL 才续期，避免每个增量都执行 EXPIRE
        long now = System.currentTimeMillis();
        Long lastExpireTime = resultExpireTimes.get(messageId);
        if (lastExpireTime == null || now - lastExpireTime >= ttl.toMillis() / 2) {
            resultStream.expire(ttl);
            resultExpireTimes.put(messageId, now);
        }
    }

    // ==================== SSE 转发 ====================

    /**
     * SSE 转发主循环：先下发 stream 事件告知结果流标识；随后按条目实时下发，事件编号为结果流条目编号；
     * 空闲时下发 ping 心跳；遇到终态、超时、客户端断开、Redis 连续读取失败时退出
     *
     * @return 是否需要主动完成连接；断开、超时回调或发送失败时由 Servlet 容器完成清理
     */
    private boolean streamResult(SseEmitter emitter, Long messageId, String lastEventId, Long tenantId) {
        // 1. 客户端断开、完成、超时时置取消标志，终止转发循环
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> cancelled.set(true));
        emitter.onError(e -> cancelled.set(true));

        // 2. 先下发 stream 事件，告知前端结果流标识（助手消息编号），用于断线续传
        StreamMessageId fromId = parseStreamMessageId(lastEventId);
        long startTime = System.currentTimeMillis();
        long timeoutMs = aiProperties.getSession().getStream().getTimeoutMs();
        long deadline = startTime + timeoutMs;
        long lostCheckTime = startTime + Math.max(timeoutMs - LOST_CHECK_ADVANCE_MILLIS, 0);
        boolean lostChecked = false;
        int errorCount = 0;
        sendEvent(emitter, AiSessionStreamEventEnum.STREAM.getEvent(), JsonUtils.toJsonString(String.valueOf(messageId)),
                null, cancelled);

        // 3. 循环读取结果流并转发，直到终态、超时或取消
        while (!cancelled.get()) {
            // 3.1 超过单连接最长时长，结束转发
            if (System.currentTimeMillis() > deadline) {
                log.warn("[streamResult][助手消息({}) 会话流转发超时]", messageId);
                return !cancelled.get();
            }
            // 3.2 从上次位置之后阻塞读取；读取失败时容错重试，连续失败达到阈值才中断，客户端可再续传
            Map<StreamMessageId, Map<String, String>> records;
            try {
                records = getResultStream(messageId).read(StreamReadArgs.greaterThan(fromId)
                        .count(READ_BATCH_SIZE).timeout(Duration.ofMillis(READ_BLOCK_MILLIS)));
            } catch (Exception e) {
                log.warn("[streamResult][助手消息({}) 会话流读取异常]", messageId, e);
                if (++errorCount >= READ_ERROR_MAX_COUNT) {
                    return !cancelled.get();
                }
                ThreadUtil.sleep(READ_ERROR_BACKOFF_MILLIS);
                continue;
            }
            errorCount = 0;
            // 3.3 阻塞窗口内无新条目时，下发空闲心跳，防止网关、浏览器因长时间无数据断开
            if (MapUtil.isEmpty(records)) {
                // 临近连接超时，结果流仍不存在：任务丢失（投递失败、worker 回填失败、结果流已过期等），
                // 回写失败并下发 error 终态，避免消息永远停在生成中、前端反复续传；任务仍在排队时不算丢失，见 failLostMessage
                if (!lostChecked && System.currentTimeMillis() >= lostCheckTime) {
                    lostChecked = true;
                    if (!getResultStream(messageId).isExists() && failLostMessage(messageId, tenantId)) {
                        log.warn("[streamResult][助手消息({}) 结果流不存在，判定生成任务丢失]", messageId);
                        sendEvent(emitter, AiSessionStreamEventEnum.ERROR.getEvent(), JsonUtils.toJsonString(LOST_MESSAGE),
                                null, cancelled);
                        return !cancelled.get();
                    }
                }
                sendEvent(emitter, AiSessionStreamEventEnum.PING.getEvent(), EMPTY_DATA, null, cancelled);
                continue;
            }
            // 3.4 按条目编号顺序下发（Redisson 返回的 Map 有序），事件编号为条目编号；遇到终态结束
            for (Map.Entry<StreamMessageId, Map<String, String>> record : records.entrySet()) {
                fromId = record.getKey();
                String type = record.getValue().get(FIELD_TYPE);
                sendEvent(emitter, type, record.getValue().get(FIELD_DATA), fromId.toString(), cancelled);
                if (AiSessionStreamEventEnum.isTerminal(type)) {
                    return !cancelled.get();
                }
            }
        }
        return false;
    }

    /**
     * 任务丢失时，把仍处于生成中的助手消息回写为失败；已完成或已失败的消息不改动
     *
     * 1. 任务仍在队列中排队（worker 繁忙尚未取走）时不是丢失：先于执行锁判断，避免短暂持锁使 worker 跳过刚取到的任务
     * 2. 持有执行锁复核：worker 正在执行（刚开始生成）或结果流已出现时不是丢失，不改动消息，继续转发
     *
     * @return 是否判定为丢失；false 表示生成仍在进行（含排队中），调用方继续转发
     */
    boolean failLostMessage(Long messageId, Long tenantId) {
<<<<<<< HEAD
        // 1. 抢不到执行锁：worker 正在执行，结果流随后出现
=======
        if (isTaskQueued(messageId)) {
            log.info("[failLostMessage][助手消息({}) 结果流不存在，生成任务仍在队列中排队，不判定丢失]", messageId);
            return false;
        }
        // 只更新仍在生成中的助手消息；回写失败只记录日志，仍按丢失处理
        return runIfUnclaimed(messageId, () -> {
            try {
                TenantUtils.execute(tenantId, () -> sessionMessageService.failGeneratingAssistantMessage(messageId));
            } catch (Exception e) {
                log.error("[failLostMessage][助手消息({}) 回写失败状态失败]", messageId, e);
            }
        });
    }

    /**
     * 投递失败（含超时等结果不确定）的补偿：只有确认尚未被 worker 接管时，才把仍在生成中的助手消息回写为失败
     *
     * 任务可能已经入队：worker 正在执行、结果流已出现（已开始或已执行完）时保留同一消息与真实结果，不改动
     *
     * @param messageId 助手消息编号
     * @return 是否已回写为失败；false 表示已被接管，或已有终态
     */
    public boolean failUnclaimedMessage(Long messageId) {
        AtomicBoolean failed = new AtomicBoolean();
        runIfUnclaimed(messageId, () -> failed.set(sessionMessageService.failGeneratingAssistantMessage(messageId)));
        return failed.get();
    }

    /**
     * 生成任务是否仍在队列中排队：消费组游标（已投递的最大编号）之后的未消费任务里有该消息
     *
     * 只读取游标之后的一小批，不扫描整个队列：
     * 1. 队列不存在：任务已无法被取到，不算排队
     * 2. 消费组不存在：worker 重建消费组后从头消费，从队列开头读取
     * 3. 未消费的任务超过一批、没有读到该消息：可能排在更后面，保守按排队处理，延后到积压消化后再判定丢失
     * 已投递给 worker（含取走后异常退出、等待认领）、已被裁剪的任务不算排队，仍按原有的丢失、超时判定收尾
     *
     * @param messageId 助手消息编号
     * @return 是否仍在排队
     */
    private boolean isTaskQueued(Long messageId) {
        RStream<String, String> taskStream = getTaskStream();
        if (!taskStream.isExists()) {
            return false;
        }
        // 1. 消费组游标：之后的任务尚未投递给任何 worker；消费组不存在时从头读取
        StreamMessageId cursor = new StreamMessageId(0, 0);
        for (StreamGroup group : taskStream.listGroups()) {
            if (RedisKeyConstants.SESSION_TASK_GROUP.equals(group.getName())) {
                cursor = group.getLastDeliveredId();
                break;
            }
        }
        // 2. 读取游标之后的一小批：range 包含起点，多读一条以跳过游标本身；游标条目已被裁剪时从其后第一条开始
        Map<StreamMessageId, Map<String, String>> records = taskStream.range(QUEUED_CHECK_BATCH_SIZE + 1,
                cursor, StreamMessageId.MAX);
        String messageIdValue = String.valueOf(messageId);
        int count = 0;
        for (Map.Entry<StreamMessageId, Map<String, String>> record : records.entrySet()) {
            if (record.getKey().equals(cursor)) {
                continue;
            }
            if (messageIdValue.equals(record.getValue().get(FIELD_MESSAGE_ID))) {
                return true;
            }
            count++;
        }
        // 3. 积压超过一批：没读到不代表不在队列中，延后判定
        return count >= QUEUED_CHECK_BATCH_SIZE;
    }

    /**
     * 持有执行锁、复核消息尚未被 worker 接管后执行
     *
     * 1. 抢不到执行锁：worker 正在执行，结果流随后出现
     * 2. 锁内复核结果流：已出现说明 worker 已执行过
     * 持锁期间 worker 跳过该任务，之后取到时按「已回填」补齐终态；停止也按同一执行锁收尾，与这里互斥
     *
     * @return 是否尚未被接管，即是否已执行 action
     */
    private boolean runIfUnclaimed(Long messageId, Runnable action) {
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return false;
        }
        try {
            // 2. 锁内复核：判定之后 worker 已执行过（结果流已出现）时不是丢失
            if (getResultStream(messageId).isExists()) {
                return false;
            }
            // 3. 只更新仍在生成中的助手消息；持锁期间 worker 跳过该任务，之后取到时按「已回填」补齐终态
            try {
                TenantUtils.execute(tenantId, () -> sessionMessageService.failGeneratingAssistantMessage(messageId));
            } catch (Exception e) {
                log.error("[failLostMessage][助手消息({}) 回写失败状态失败]", messageId, e);
            }
            return true;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 发送单个 SSE 事件；发送异常说明客户端已断开，置取消标志以终止转发
     *
     * @param data JSON 文本，原样下发
     */
    private static void sendEvent(SseEmitter emitter, String event, String data, String id, AtomicBoolean cancelled) {
        if (cancelled.get()) {
            return;
        }
        try {
            SseEmitter.SseEventBuilder builder = SseEmitter.event().name(event).data(StrUtil.blankToDefault(data, EMPTY_DATA));
            if (StrUtil.isNotBlank(id)) {
                builder.id(id);
            }
            emitter.send(builder);
        } catch (Exception e) {
            cancelled.set(true);
        }
    }

    private static void sendErrorAndComplete(SseEmitter emitter, String message) {
        try {
            emitter.send(SseEmitter.event().name(AiSessionStreamEventEnum.ERROR.getEvent())
                    .data(JsonUtils.toJsonString(StrUtil.blankToDefault(message, "生成失败"))));
        } catch (Exception ignored) {
            // 客户端已断开，由 Servlet 容器清理连接
            return;
        }
        emitter.complete();
    }

    // ==================== 通用方法 ====================

    private RStream<String, String> getTaskStream() {
        return redissonClient.getStream(RedisKeyConstants.SESSION_TASK_STREAM, StringCodec.INSTANCE);
    }

    private RStream<String, String> getResultStream(Long messageId) {
        return redissonClient.getStream(String.format(RedisKeyConstants.SESSION_RESULT_STREAM, messageId), StringCodec.INSTANCE);
    }

    private RBucket<String> getStopBucket(Long messageId) {
        return redissonClient.getBucket(String.format(RedisKeyConstants.SESSION_STOP, messageId), StringCodec.INSTANCE);
    }

<<<<<<< HEAD
=======
    /**
     * 续接时执行用户已允许的工具：暂停时随分块保存在上一条助手消息的确认上，结果写回该确认，由上下文视图按原 tool call 回放给模型
     *
     * 1. 只执行一次：先在短事务内认领（锁行重读，核验续接占位、原 tool call、执行权后登记开始执行的时间），提交之后才执行；
     *    认领不到时（重复投递、接管、并发的执行方已认领）不再执行，没有保存结果的按「结果未知」回放，不自动重跑
     * 2. 执行的目标与入参取自认领时锁内重读的确认，即用户允许的原 tool call；经工具包装执行，与模型发起的调用一样经过 Hook、
     *    展示与次数上限，确认闸门按已允许放行，Hook 改写入参时不执行，执行过程登记在本条续接消息里
     * 3. 工具失败时把错误说明作为结果；生成被停止时抛出，按停止收尾。失去执行权的旧执行方不写回结果
     *
     * @param context             运行上下文
     * @param messageId           续接的助手消息编号
     * @param sessionId           会话编号
     * @param originalUserMessage 本轮的原提问，可为空
     * @param toolCallbacks       已包装的工具
     * @param toolContext         工具上下文
     * @param lock                执行锁
     * @param workerThreadId      worker 线程编号，用于校验执行锁归属
     */
    private void executeApprovedTool(RunContext context, Long messageId, Long sessionId,
                                     AiSessionMessageDO originalUserMessage, List<ToolCallback> toolCallbacks,
                                     AiToolContext toolContext, RLock lock, long workerThreadId) {
        // 1.1 找到本次续接对应的确认：原提问之后的最后一条消息，确认已允许、记录的续接占位是本条、还没执行
        if (originalUserMessage == null) {
            return;
        }
        AiSessionMessageDO message = CollUtil.getLast(sessionMessageService.getNormalSessionMessageList(
                sessionId, originalUserMessage.getId(), messageId));
        AiSessionMessageDO.Ask candidate = message != null ? AiAskQuestionUtils.getAsk(message.getParts()) : null;
        if (!AiAskQuestionUtils.isConfirm(candidate) || !Boolean.TRUE.equals(candidate.getApproved())
                || ObjUtil.notEqual(candidate.getContinuationMessageId(), messageId) || candidate.getExecuteTime() != null) {
            return;
        }
        // 1.2 认领：短事务内锁行重读并登记开始执行，提交之后才执行；认领前已停止、失去执行权时抛出，不登记
        AiSessionMessageDO.Ask ask = sessionMessageService.claimApprovedToolCall(message.getId(), messageId, sessionId,
                candidate.getToolCallId(), () -> {
                    synchronized (context) {
                        context.checkActive();
                        checkTaskLock(lock, workerThreadId);
                    }
                });
        if (ask == null) {
            log.warn("[executeApprovedTool][助手消息({}) 工具({}) 没有认领到，不再执行]", message.getId(), candidate.getToolName());
            return;
        }

        // 2. 执行：工具已不在本轮的工具列表里（Agent 改了配置）时不执行，说明原因
        String output;
        ToolCallback callback = CollUtil.findOne(toolCallbacks,
                item -> ask.getToolName().equals(item.getToolDefinition().name()));
        if (callback == null) {
            output = StrUtil.format(TOOL_CONFIRM_UNAVAILABLE_RESULT, ask.getToolName());
        } else {
            Map<String, Object> toolContextMap = new HashMap<>();
            toolContextMap.put(AiToolContext.TOOL_CONTEXT_KEY, toolContext);
            toolContextMap.put(AiChatUtils.TOOL_CONTEXT_TENANT_ID, toolContext.getTenantId());
            toolContext.getApprovedToolName().set(ask.getToolName());
            // 请求确认的时间：执行目标（Agent 绑定、MCP 配置）在这之后有变化时，工具不执行，见 AiMcpToolProvider
            toolContext.getApprovedConfirmTime().set(getConfirmStartTime(message.getParts()));
            try {
                output = StrUtil.nullToEmpty(callback.call(StrUtil.blankToDefault(ask.getArguments(), "{}"),
                        new ToolContext(toolContextMap)));
            } catch (ToolExecutionException e) {
                // 预期内的错误：与工具循环一致，把原因作为结果
                output = AiCommonUtils.getErrorMessage(e);
            } catch (RuntimeException e) {
                if (context.isStopped()) {
                    throw e;
                }
                log.warn("[executeApprovedTool][助手消息({}) 已允许的工具({}) 执行失败]", messageId, ask.getToolName(), e);
                output = StrUtil.format(TOOL_CONFIRM_FAILED_RESULT, ask.getToolName(),
                        AiCommonUtils.getErrorMessage(e));
            } finally {
                toolContext.getApprovedToolName().set(null);
                toolContext.getApprovedConfirmTime().set(null);
            }
        }

        // 3. 保存结果：续接与之后的历史回放都按它还原，不重复执行。工具已执行，停止不影响保存；失去执行权时不写回
        if (!sessionMessageService.updateApprovedToolCallResult(message.getId(), ask.getToolCallId(), ask.getExecuteTime(),
                AiAskQuestionUtils.buildConfirmResult(output), () -> checkTaskLock(lock, workerThreadId))) {
            log.warn("[executeApprovedTool][助手消息({}) 保存工具({}) 结果失败]", message.getId(), ask.getToolName());
        }
    }

    /**
     * 获得工具调用确认登记「待确认」的时间：确认所在 tool 分块的开始时间
     *
     * @param parts 确认所在助手消息的分块
     * @return 毫秒时间戳；找不到时为空
     */
    private static Long getConfirmStartTime(List<AiSessionMessageDO.Part> parts) {
        AiSessionMessageDO.Part part = CollUtil.findOne(parts, item -> item.getToolCall() != null
                && AiAskQuestionUtils.isConfirm(item.getToolCall().getAsk()));
        return part != null ? part.getToolCall().getStartTime() : null;
    }

    /**
     * 是否已请求停止：按取值判断，压缩阶段的标记不算停止
     */
    private boolean isStopRequested(Long messageId) {
        return STOP_VALUE_REQUESTED.equals(getStopBucket(messageId).get());
    }

    /**
     * 获得停止通知的主题
     */
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    private RTopic getStopTopic() {
        return redissonClient.getTopic(RedisKeyConstants.SESSION_STOP_TOPIC, StringCodec.INSTANCE);
    }

    /**
     * 解析结果流条目编号（格式为 毫秒时间戳-序号）；为空或非法时从头读取
     */
    static StreamMessageId parseStreamMessageId(String id) {
        if (StrUtil.isBlank(id)) {
            return new StreamMessageId(0, 0);
        }
        List<String> parts = StrUtil.split(id.trim(), '-');
        if (parts.size() != 2 || !NumberUtil.isLong(parts.get(0)) || !NumberUtil.isLong(parts.get(1))) {
            return new StreamMessageId(0, 0);
        }
        return new StreamMessageId(Long.parseLong(parts.get(0)), Long.parseLong(parts.get(1)));
    }

    /**
     * 生成结果：实际模型、请求编号与用量；失败、停止时保留已知部分
     */
    @Data
    static class GenerateResult {

        private Long modelId;
        private String model;
        private String requestId;
        private Long inputTokens;
        private Long outputTokens;
        private Long totalTokens;

        /**
         * 转换为 usage 事件数据
         */
        Map<String, Object> toUsage() {
            Map<String, Object> usage = new LinkedHashMap<>();
            usage.put("modelId", modelId);
            usage.put("model", model);
            usage.put("inputTokens", inputTokens);
            usage.put("outputTokens", outputTokens);
            usage.put("totalTokens", totalTokens);
            return usage;
        }

    }

    /**
     * 生成的运行上下文
     *
     * 停止与结束互斥，结束后迟到的停止不再中断线程
     */
    static class RunContext {

        /**
         * 生成线程，即 worker 线程
         */
        private final Thread thread;
        /**
         * 是否已结束
         */
        private boolean finished;
        /**
         * 停止提示；为空表示未停止
         */
        private String stopNotice;

        RunContext(Thread thread) {
            this.thread = thread;
        }

        /**
         * 停止生成：中断生成线程；已结束、已停止时忽略
         *
         * @param notice 停止提示
         */
        synchronized void cancel(String notice) {
            if (finished || stopNotice != null) {
                return;
            }
            stopNotice = notice;
            thread.interrupt();
        }

        /**
         * 是否已停止
         */
        synchronized boolean isStopped() {
            return stopNotice != null;
        }

        /**
         * 校验生成仍在进行，已停止或已结束时中止后续步骤
         */
        synchronized void checkActive() {
            if (finished || stopNotice != null) {
                throw new CancellationException(StrUtil.blankToDefault(stopNotice, "生成已结束"));
            }
        }

        /**
         * 结束生成，并清除 worker 线程的中断标志；需在 worker 线程调用
         *
         * @return 停止提示；未停止时为空
         */
        synchronized String finish() {
            finished = true;
            Thread.interrupted();
            return stopNotice;
        }

    }

}
