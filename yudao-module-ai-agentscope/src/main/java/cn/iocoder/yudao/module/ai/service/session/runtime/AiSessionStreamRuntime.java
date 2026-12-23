package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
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
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants;
import cn.iocoder.yudao.module.ai.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionCompactionTriggerEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionStreamEventEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.a2a.AiA2aClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.model.AiRequestLogModel;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.bo.AiSessionSubAgentChainRespBO;
import cn.iocoder.yudao.module.ai.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai.tool.AiHarnessToolInterceptor;
import cn.iocoder.yudao.module.ai.tool.AiToolCallbackRecorder;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.tool.mcp.AiMcpToolSearchNativeTool;
import cn.iocoder.yudao.module.ai.tool.todo.AiTodoWriteNativeTool;
import cn.iocoder.yudao.module.ai.util.AiA2aUtils;
import cn.iocoder.yudao.module.ai.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiDocumentUtils;
import cn.iocoder.yudao.module.ai.util.AiFileTypeUtils;
import cn.iocoder.yudao.module.ai.util.AiReasoningUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiSubAgentUtils;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.PendingEntry;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamGroup;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamPendingRangeArgs;
import org.redisson.api.stream.StreamRangeArgs;
import org.redisson.api.stream.StreamReadArgs;
import org.redisson.api.stream.StreamReadGroupArgs;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.URLSource;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.search.ToolSearchTool;
import io.agentscope.harness.agent.HarnessAgent;
import org.redisson.client.codec.StringCodec;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_MESSAGE_COMPACTING;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_REASONING_CONFIG_INVALID;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_MESSAGE_IMAGE_URL_NOT_SUPPORTED;

/**
 * AI 会话流运行时：会话流的「投递 / 续传入口 + 生成 worker + 结果流 + SSE 转发」一体
 *
 * 【完整流程】
 * 1. 发送（请求侧，由 AiSessionMessageService 调用）：{@link #submit} 投递任务（XADD 任务队列）→ {@link #open} 打开 SSE 连接
 * 2. 生成（worker 侧，{@link #start} 拉起的消费线程）：{@link #consumeLoop} → {@link #handleTask} → {@link #generate}；
 *    内容分块经 {@link AiSessionMessagePartBuffer} 增量写入结果流，结束后回填助手消息并 XACK
 * 3. 下发与续传（连接侧）：{@link #streamResult} 从结果流 XREAD 转发为 SSE；携带 lastEventId 时从断点之后重放，不重新生成
 * 4. 停止（请求侧）：{@link #cancelMessage} 按助手消息写入停止意图并广播，执行节点中断生成；排队中的任务直接收尾
 * 5. 上下文压缩（worker 侧）：{@link #generate} 在首个对话请求之前按阈值同步压缩，或在首个请求被拒为输入超窗后补救一次，
 *    见 {@link #compact}；同一轮合计最多一次摘要，压缩阶段不接受用户停止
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
    private static final String SSE_THREAD_NAME_PREFIX = "ai-session-sse-";
    /**
     * 生成 worker 线程名前缀，完整线程名为「前缀 + 消费者名」
     */
    private static final String WORKER_THREAD_NAME_PREFIX = "ai-session-";
    /**
     * 停止意图检查线程名
     */
    private static final String STOP_THREAD_NAME = "ai-session-stop-";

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
     * 压缩阶段标记的过期缓冲，单位：毫秒；过期时间 = 摘要调用超时 + 缓冲，worker 异常退出后自动释放
     */
    private static final long COMPACTION_PHASE_BUFFER_MILLIS = 30_000;

    /**
     * 续接时已允许的工具不在本轮工具列表里的结果说明
     */
    static final String TOOL_CONFIRM_UNAVAILABLE_RESULT = "工具（{}）已不可用，没有执行";
    /**
     * 续接时已允许的工具执行失败的结果说明
     */
    static final String TOOL_CONFIRM_FAILED_RESULT = "工具（{}）执行失败：{}";

    /**
     * 停止意图键的取值：用户已请求停止
     */
    static final String STOP_VALUE_REQUESTED = "1";
    /**
     * 停止意图键的取值前缀：worker 正在压缩上下文；与停止意图共用一个键、先到先得。
     * 完整取值为「前缀 + 本次压缩的唯一标识」，退出时只释放自己写入的那一个，不会清掉其他执行方的标记
     */
    static final String STOP_VALUE_COMPACTING_PREFIX = "compacting:";
    /**
     * 压缩阶段标记的后缀：压缩期间收到了用户的停止请求。摘要不被打断，压缩结束后由 worker 改写为停止意图，再停止本轮
     */
    static final String STOP_VALUE_COMPACTING_STOP_SUFFIX = ":stop";
    /**
     * 停止意图键写入时，与压缩阶段标记竞争的最大重试次数
     */
    private static final int STOP_VALUE_SET_MAX_ATTEMPTS = 3;
    /**
     * 停止标记的“比较并替换 + 过期时间”脚本：KEYS[1] 停止标记，ARGV 依次是期望值、新值、过期毫秒数
     */
    private static final String STOP_VALUE_COMPARE_AND_SET_SCRIPT = "if redis.call('get', KEYS[1]) == ARGV[1] then "
            + "redis.call('set', KEYS[1], ARGV[2], 'PX', ARGV[3]) return 1 end return 0";

    /**
     * 上下文压缩事件的状态：开始
     */
    static final String COMPACTION_STATUS_STARTED = "started";
    /**
     * 上下文压缩事件的状态：结束，不论摘要成功还是失败
     */
    static final String COMPACTION_STATUS_FINISHED = "finished";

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
     * 上下文过长的提示：本轮的固定内容或历史超出实际模型的输入预算，或供应商明确以输入超窗拒绝
     */
    static final String CONTEXT_TOO_LONG_MESSAGE = "上下文过长，本轮无法继续，请缩短输入或新开会话";

    /**
     * SSE 转发异常的提示；只是连接异常，后台生成不受影响，可刷新后续传
     */
    static final String TRANSPORT_ERROR_MESSAGE = "会话连接异常，请刷新后重试";
    /**
     * 沙箱本次不可用时追加到系统指令的说明：不挂沙箱工具，由模型告知用户原因
     */
    static final String SANDBOX_UNAVAILABLE_PROMPT = "## 沙箱\n本 Agent 配置了沙箱，但本次%s。"
            + "本次回复无法执行命令或读写沙箱文件，需要时请如实告知用户原因，不要假装已经执行。";

    /**
     * 空数据的 JSON 文本，用于 ping 等无数据事件
     */
    private static final String EMPTY_DATA = "\"\"";

    /**
     * 附件消息模板
     */
    private static final String ATTACHMENT_USER_MESSAGE_TEMPLATE = "使用 <Attachment></Attachment> 标记用户本轮上传的附件内容:\n\n%s\n\n"
            + "回答要求：\n- 避免提及 <Attachment></Attachment> 附件的编码格式。";

    /**
     * 每次回复创建的 HarnessAgent 的名称
     */
    private static final String HARNESS_AGENT_NAME = "session";
    /**
     * HarnessAgent 轮数兜底在「工具调用次数上限的两倍」之外额外留出的轮数
     */
    private static final int HARNESS_AGENT_EXTRA_ITERS = 8;

    private static final String FIELD_MESSAGE_ID = "messageId";
    private static final String FIELD_AGENT_ID = "agentId";
    private static final String FIELD_SESSION_ID = "sessionId";
    private static final String FIELD_CONTENT = "content";
    private static final String FIELD_ATTACHMENT_URLS = "attachmentUrls";
    private static final String FIELD_TENANT_ID = "tenantId";
    /**
     * 续接任务标记：用户回答 ask_question 后，按原 tool call 续接，不再追加当前提问与附件
     */
    private static final String FIELD_CONTINUATION = "continuation";
    /**
     * 续轮任务标记：根会话空闲时读取后台子 Agent 的结果，只有模型输入，没有用户提问
     */
    private static final String FIELD_MODEL_ONLY = "modelOnly";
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
    private AiSandboxInstanceService sandboxInstanceService;
    @Resource
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    @Resource
    private AiHookService hookService;

    @Resource
    private AiMemoryTool memoryTool;
    @Resource
    private AiSessionCompactor sessionCompactor;
    @Resource
    private AiSessionEventManager sessionEventManager;

    /**
     * 工具提供方：Skills、MCP、知识库、联网等，按 Spring 注入顺序装配
     */
    @Resource
    private List<AiToolProvider> toolProviders;
    /**
     * 原生任务清单：HarnessAgent 自带的 todo_write，平台负责开关、预算与分块映射
     */
    @Resource
    private AiTodoWriteNativeTool todoWriteNativeTool;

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

    /**
     * 异常链上是否包含指定的 Redis 错误码
     */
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
     * @param attachmentUrls 本轮附件地址数组
     */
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

    private void submit(Long messageId, Long agentId, Long sessionId, String content,
                        List<String> attachmentUrls, boolean continuation, boolean modelOnly) {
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
        if (CollUtil.isNotEmpty(attachmentUrls)) {
            fields.put(FIELD_ATTACHMENT_URLS, JsonUtils.toJsonString(attachmentUrls));
        }
        if (continuation) {
            fields.put(FIELD_CONTINUATION, Boolean.TRUE.toString());
        }
        if (modelOnly) {
            fields.put(FIELD_MODEL_ONLY, Boolean.TRUE.toString());
        }

        // 2. 投递到任务队列，超过最大长度时近似裁剪最早的任务
        getTaskStream().add(StreamAddArgs.entries(fields).trimNonStrict().maxLen(TASK_STREAM_MAX_LENGTH).noLimit());
    }

    /**
     * 助手消息的结果流是否存在：存在说明 worker 已开始执行（或已执行完）
     *
     * 用于续接投递的恢复：回答已提交、续接占位仍在生成中且结果流不存在时，可以重新投递同一占位
     *
     * @param messageId 助手消息编号
     * @return 是否存在
     */
    public boolean isResultStreamExists(Long messageId) {
        return getResultStream(messageId).isExists();
    }

    /**
     * 打开 SSE 连接：从结果流 lastEventId 之后转发（为空则从头重放），生成由 worker 异步完成
     *
     * @param messageId   助手消息编号
     * @param lastEventId 已收到的最后一个事件编号，可为空
     * @return SSE 连接
     */
    public SseEmitter open(Long messageId, String lastEventId) {
        return open(messageId, lastEventId, true);
    }

    /**
     * 打开 SSE 连接，可指定是否检查任务丢失
     *
     * @param messageId   助手消息编号
     * @param lastEventId 已收到的最后一个事件编号，可为空
     * @param lostCheck   临近连接超时、结果流仍不存在时，是否判定任务丢失并回写失败。
     *                    查看子 Agent 会话时为 false：后台子 Agent 可能仍在排队等待 worker，不能由查看方改成失败
     * @return SSE 连接
     */
    public SseEmitter open(Long messageId, String lastEventId, boolean lostCheck) {
        SseEmitter emitter = new SseEmitter(aiProperties.getSession().getStream().getTimeoutMs());
        // 转发线程没有租户上下文，判定任务丢失后回写消息时使用
        Long tenantId = TenantContextHolder.getTenantId();
        try {
            sseExecutor.execute(() -> {
                try {
                    // 发送失败后由 Servlet 容器清理连接，不能再次 complete，避免与请求回收竞争
                    if (streamResult(emitter, messageId, lastEventId, tenantId, lostCheck)) {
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
     * 打开跟随会话的 SSE 连接：先转发指定的助手消息，结束后仍有后台子 Agent、或可能自动续轮时不关闭，同一连接继续接收：
     * 1. 子 Agent 结束：subagent_done 事件，由 {@link AiSessionEventManager} 下发
     * 2. 新的回复（例如自动续轮）：按编号逐条转发上一条之后的助手消息（含已结束的），stream 事件带新的助手消息编号，之后照常 delta、part、done 等
     * 都没有时下发 idle 后关闭；单连接超过最长时长、读取失败等未到终态的结束照常关闭，由前端回读消息列表后续传
     *
     * 同一连接同时只转发一条回复；会话有新的回复、子 Agent 结束时由 {@link AiSessionEventManager} 触发复查，等待期间不占用转发线程
     *
     * @param sessionId   根会话编号，调用方已校验归属
     * @param messageId   先转发的助手消息编号：发送、续传的消息，或重新进入会话时最近一条助手消息；
     *                    已结束、结果流已过期的不转发，直接接着找之后的回复
     * @param lastEventId 已收到的最后一个事件编号，只用于 messageId，可为空
     * @return SSE 连接
     */
    public SseEmitter openFollow(Long sessionId, Long messageId, String lastEventId) {
        SseEmitter emitter = new SseEmitter(aiProperties.getSession().getStream().getTimeoutMs());
        SessionFollower follower = new SessionFollower(emitter, sessionId, messageId, lastEventId,
                TenantContextHolder.getTenantId());
        // 1. 登记连接：先登记再复查，复查期间的事件不会漏掉；结束、超时、出错时取消转发并移除
        sessionEventManager.addSubscriber(sessionId, emitter, follower::trigger);
        Runnable cancel = () -> {
            follower.cancelled.set(true);
            sessionEventManager.removeSubscriber(sessionId, emitter);
        };
        emitter.onCompletion(cancel);
        emitter.onTimeout(cancel);
        emitter.onError(e -> cancel.run());
        // 2. 开始转发、复查
        follower.trigger();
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
     * @param sessionId  会话编号
     * @param deferrable 正在压缩上下文时，是否把停止记录下来、等压缩结束后再生效。
     *                   删除会话传 false：压缩中直接拒绝，避免会话已删、后台还在继续执行
     */
    public void cancel(Long sessionId, boolean deferrable) {
        // 1. 按请求时刻定位生成中的助手消息；之后发送的新一轮不受影响
        List<Long> messageIds = sessionMessageService.getGeneratingAssistantMessageIdList(sessionId);
        // 2. 逐条停止
        messageIds.forEach(messageId -> cancelMessage(messageId, deferrable));
    }

    /**
     * 停止指定的助手消息：用户主动停止时调用方已确认消息归属、在请求时刻仍在生成中
     *
     * 只作用于这一条消息：迟到的请求不会停掉之后的新一轮；消息已结束时，停止意图随过期时间清除，不影响其它消息
     *
     * @param messageId  助手消息编号
     * @param deferrable 正在压缩上下文时，是否把停止记录下来、等压缩结束后再生效：用户主动停止传 true，
     *                   摘要不被打断，压缩结束后再停止本轮；删除会话传 false，见 {@link #cancel(Long, boolean)}
     */
    public void cancelMessage(Long messageId, boolean deferrable) {
        Duration ttl = Duration.ofSeconds(aiProperties.getSession().getStream().getTtlSeconds());
        // 1.1 写入停止意图：worker 执行前、执行中都会检查，与结果流的过期时间一致
        // 1.2 广播停止通知，执行节点即时中断。记在压缩阶段标记上的停止不广播：摘要不被打断，由 worker 在压缩结束后处理
        if (requestStop(messageId, ttl, deferrable)) {
            getStopTopic().publish(String.valueOf(messageId));
        }
        // 2. 没有 worker 执行时（排队中，或 worker 已退出、只留下还没过期的压缩阶段标记），直接收尾
        cancelQueuedTask(messageId);
    }

    /**
     * 写入停止意图：停止意图必须落到 Redis，不能只依赖广播
     *
     * 只用 NX 写入，不覆盖已有取值。写入失败时按键的当前取值处理：
     * 1. 已是停止意图：完成
     * 2. 是压缩阶段标记：允许延后时，用 CAS 给标记追加停止后缀，摘要不被打断，由 worker 在压缩结束后改写为停止意图；
     *    不允许延后时明确拒绝
     * 3. 读取为空、或 CAS 失败：标记刚被释放、过期或改写，重试
     * 重试用尽仍未写入时拒绝、由用户稍后重试：直接写入会覆盖 worker 刚写入的压缩阶段标记，停止意图没有落地时也不能广播
     *
     * @return true 停止意图已写入，可以广播；false 停止已记在压缩阶段标记上，等压缩结束后生效
     */
    private boolean requestStop(Long messageId, Duration ttl, boolean deferrable) {
        RBucket<String> stopBucket = getStopBucket(messageId);
        for (int i = 0; i < STOP_VALUE_SET_MAX_ATTEMPTS; i++) {
            // 1. 键不存在：NX 写入停止意图
            if (stopBucket.setIfAbsent(STOP_VALUE_REQUESTED, ttl)) {
                return true;
            }
            // 2. 键已存在：按当前取值处理
            String value = stopBucket.get();
            // 2.1 已是停止意图（重复停止）：完成
            if (STOP_VALUE_REQUESTED.equals(value)) {
                return true;
            }
            // 2.2 读取为空或是其它取值：键刚被释放、过期，重试写入
            if (!StrUtil.startWith(value, STOP_VALUE_COMPACTING_PREFIX)) {
                continue;
            }
            // 3. 是压缩阶段标记：不允许延后（删除会话）时拒绝
            if (!deferrable) {
                throw exception(SESSION_MESSAGE_COMPACTING);
            }
            // 3.1 标记上已经记了停止（压缩期间重复停止）：不再改写
            if (value.endsWith(STOP_VALUE_COMPACTING_STOP_SUFFIX)) {
                return false;
            }
            // 3.2 给标记追加停止后缀；CAS 失败说明标记刚被释放或改写，重试。
            // 改写与过期时间在同一条原子命令里：不会出现“已受理但没有过期时间”的中间状态，worker 异常退出后标记仍会自动释放。
            // 已受理的停止用停止意图的过期时间（不短于压缩阶段的）：压缩除了摘要调用还有行锁等待与提交，
            // 标记不能在压缩结束前过期，否则已受理的停止会丢失
            Duration phaseTtl = getCompactionPhaseTtl();
            if (compareAndSetStopValue(messageId, value, value + STOP_VALUE_COMPACTING_STOP_SUFFIX,
                    ttl.compareTo(phaseTtl) > 0 ? ttl : phaseTtl)) {
                return false;
            }
        }
        // 4. 重试用尽仍未写入：拒绝，由用户稍后重试
        throw exception(SESSION_MESSAGE_COMPACTING);
    }

    /**
     * 收尾无人执行的任务：抢到执行锁说明没有 worker 在生成，保留已有结果并标记已停止
     *
     * 任务记录仍在队列中，之后由 worker 按「已回填」补齐终态并确认，不再调用模型
     */
    private void cancelQueuedTask(Long messageId) {
        // 1. 抢执行锁：抢不到说明有 worker 正在生成，由它收到停止后自己收尾
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return;
        }
        try {
            // 2. 消息已不在生成中（已被其他执行方收尾）：不处理
            AiSessionMessageDO message = sessionMessageService.getSessionMessage(messageId);
            if (message == null || !AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
                return;
            }
            // 3. 保留结果流里已有的内容，回填为已停止；回填成功后再发 done，前端收到 done 时能读到完整消息
            Integer status = AiSessionMessageStatusEnum.STOPPED.getStatus();
            if (saveAssistantMessage(messageId, message.getSessionId(), readPartialResult(messageId), null, status)) {
                appendDone(messageId, status);
            }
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

    /**
     * 助手消息是否已超时：创建时间早于「流超时 + 认领缓冲」之前
     */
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
                if (isStopRequested(messageId)) {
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
        // 1.2 回填成功后 XACK 可能失败，补齐缺失终态后确认，不再调用模型；
        // 回填之后、续轮之前退出的，在这里补做续轮检查
        if (!AiSessionMessageStatusEnum.isGenerating(message.getStatus())) {
            completeTaskResult(message, lock, workerThreadId);
            wakeBeforeAck(messageId, lock, workerThreadId);
            ackTask(recordId);
            return;
        }
        // 1.3 接管任务不重跑，保留结果流中的部分输出；新任务已有结果时同样按中断处理
        Long sessionId = Convert.toLong(fields.get(FIELD_SESSION_ID));
        if (reclaimed || getResultStream(messageId).isExists()) {
            interruptTask(messageId, sessionId, lock, workerThreadId);
            // 确认任务；以上任一步失败时保留 pending，交由后续接管收尾
            wakeBeforeAck(messageId, lock, workerThreadId);
            ackTask(recordId);
            return;
        }

        // 2. 解析任务字段
        Long agentId = Convert.toLong(fields.get(FIELD_AGENT_ID));
        String content = fields.get(FIELD_CONTENT);
        List<String> attachmentUrls = StrUtil.isNotBlank(fields.get(FIELD_ATTACHMENT_URLS))
                ? JsonUtils.parseArray(fields.get(FIELD_ATTACHMENT_URLS), String.class) : Collections.emptyList();
        boolean continuation = Boolean.parseBoolean(fields.get(FIELD_CONTINUATION));
        boolean modelOnly = Boolean.parseBoolean(fields.get(FIELD_MODEL_ONLY));

        // 3. 执行生成并统一收尾后确认任务；失去执行权时不确认，由后续接管清理，不能在 finally 中无条件确认
        if (runTask(messageId, agentId, sessionId, content, attachmentUrls, continuation, modelOnly,
                null, lock, workerThreadId) == null) {
            return;
        }
        wakeBeforeAck(messageId, lock, workerThreadId);
        ackTask(recordId);
    }

    /**
     * 确认任务之前的自动续轮检查：回填终态时已检查过一次（失败只记录日志），这里再检查一次，失败时抛出、保留任务记录，
     * 由之后的接管（见 1.2）重试；检查是幂等的，已续轮、不满足条件时不处理
     */
    private void wakeBeforeAck(Long messageId, RLock lock, long workerThreadId) {
        checkTaskLock(lock, workerThreadId);
        sessionService.wakeAfterMessageFinished(messageId);
        checkTaskLock(lock, workerThreadId);
    }

    /**
     * 执行一次生成并收尾：登记运行上下文 → 调用模型 → 判定终态 → 回填消息并下发 error、done
     *
     * worker 执行任务、同步子 Agent 都经由这里；同步子 Agent 在上层的工具线程执行，运行上下文挂在上层之下，上层停止时随之停止
     *
     * @param parentContext 上层回复的运行上下文；不是同步子 Agent 时为 null
     * @return 终态；失去执行权时返回 null，留给新持有者处理
     */
    private Integer runTask(Long messageId, Long agentId, Long sessionId, String content, List<String> attachmentUrls,
                            boolean continuation, boolean modelOnly, RunContext parentContext,
                            RLock lock, long workerThreadId) {
        // 1. 登记运行上下文，供停止时中断生成线程；同步子 Agent 挂到上层之下，上层已停止时立即停止
        RunContext context = new RunContext(Thread.currentThread());
        registerRunContext(messageId, context);
        if (parentContext != null) {
            parentContext.addChild(context);
        }
        // 增量回调可能在模型线程执行，因此按 worker 线程编号校验锁归属；停止后不再写入增量
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer((event, data) -> {
            synchronized (context) {
                context.checkActive();
                checkTaskLock(lock, workerThreadId);
                appendResult(messageId, event, JsonUtils.toJsonString(data));
            }
        });
        GenerateResult result = new GenerateResult();

        // 2. 标记生成开始，再调用模型
        Exception failure = null;
        String stopNotice;
        try {
            // 2.1 节点已停机，或排队期间已被停止时，不再调用模型
            context.checkActive();
            if (isStopRequested(messageId)) {
                context.cancel(TERMINATED_NOTICE);
            }
            context.checkActive();
            // 2.2 标记生成已开始；长思考没有增量时，续传也不会误判结果流丢失
            checkTaskLock(lock, workerThreadId);
            appendResult(messageId, AiSessionStreamEventEnum.PING.getEvent(), EMPTY_DATA);
            generate(context, buffer, result, messageId, agentId, sessionId, content,
                    attachmentUrls, continuation, modelOnly, lock, workerThreadId);
        } catch (Exception e) {
            failure = e;
        } finally {
            // 2.3 结束上下文并清除中断标志，之后的停止不再生效；冻结缓冲，仍在执行的工具改为结果未知
            stopNotice = context.finish();
            runContexts.remove(messageId, context);
            if (parentContext != null) {
                parentContext.removeChild(context);
            }
            // 正常结束时保留已登记的「待确认」工具，等用户确认后续接；停止、失败时改为没有执行
            buffer.freeze(stopNotice == null && failure == null);
            // 2.4 沙箱的本轮执行收尾：在回填终态之前，结束本轮在容器里启动的进程并刷新活跃时间；不回收容器、不删除目录，容器与文件留给下一次执行。
            // 发起时无需另行刷新：ensureSandboxInitialized 复用运行中的容器、重建或新建容器时都已写入活跃时间；
            // 每次沙箱工具调用完成后也会刷新（见 AiSandboxToolCallback），闲置从最近一次调用或本轮收尾算起。
            // 单次长命令执行期间没有刷新：防止误回收仍靠回收 Job 跳过有生成中回复的会话（见 AiSandboxInstanceServiceImpl#recycleInstance），不能去掉
            finishSandboxExecution(messageId, context.takeSandbox());
        }

        // 3. 判定终态：停止、失败、成功
        Integer status;
        String errorNotice = null;
        if (stopNotice != null) {
            // 3.1 停止：保留已生成的内容；人工停止为「已停止」，节点停机中断为「失败」并另写 error
            log.info("[runTask][助手消息({}) 生成已停止，原因({})]", messageId, stopNotice);
            boolean terminated = TERMINATED_NOTICE.equals(stopNotice);
            status = terminated ? AiSessionMessageStatusEnum.STOPPED.getStatus() : AiSessionMessageStatusEnum.FAILED.getStatus();
            errorNotice = terminated ? null : stopNotice;
        } else if (failure != null) {
            // 3.2 失败：失去锁的旧 worker 不得再写结果、终态或 XACK，留给新持有者处理
            if (!lock.isHeldByThread(workerThreadId)) {
                return null;
            }
            log.warn("[runTask][助手消息({}) 生成失败]", messageId, failure);
            status = AiSessionMessageStatusEnum.FAILED.getStatus();
            errorNotice = buildFailedNotice(failure);
        } else {
            // 3.3 成功：回填完整结果
            status = AiSessionMessageStatusEnum.SUCCESS.getStatus();
        }
        // 4. 统一收尾：回填终态，再下发 error、done
        finishMessage(messageId, sessionId, buffer, result, status, errorNotice, lock, workerThreadId);
        return status;
    }

    /**
     * 生成失败时下发的错误提示：上下文过长、平台不支持图片链接、思考参数无法发送时给出明确原因，其它失败统一为 {@link #FAILED_NOTICE}，不透出原始异常
     *
     * @param failure 生成失败的异常
     * @return 错误提示
     */
    private static String buildFailedNotice(Exception failure) {
        if (failure instanceof ContextTooLongException) {
            return CONTEXT_TOO_LONG_MESSAGE;
        }
        // 续接时恢复的原提问带图片、平台不支持图片链接（见 validateImageInputSupported）：文案只含平台名，不含附件地址
        if (failure instanceof ServiceException
                && SESSION_MESSAGE_IMAGE_URL_NOT_SUPPORTED.getCode().equals(((ServiceException) failure).getCode())) {
            return failure.getMessage();
        }
        // 走 OpenAI Responses 时思考参数有发不出的键（见 AiReasoningUtils#validateResponsesReasoningOptions）：文案只含参数名，提示调整模型配置
        if (failure instanceof ServiceException
                && MODEL_REASONING_CONFIG_INVALID.getCode().equals(((ServiceException) failure).getCode())) {
            return failure.getMessage();
        }
        return FAILED_NOTICE;
    }

    /**
     * 沙箱的本轮执行收尾：结束本轮进程、刷新活跃时间（闲置回收从这里计时），不回收容器、不删除目录。
     * 提问（ask_question）结束本轮时同样收尾：后台命令随本轮结束，文件保留，用户回答后的续接沿用同一容器。
     * 失败只记录日志，不影响收尾；容器状态不明时由回收 Job 之后核对
     */
    private void finishSandboxExecution(Long messageId, AiSandboxRuntimeBO sandbox) {
        if (sandbox == null) {
            return;
        }
        try {
            sandboxInstanceService.finishSandboxExecution(sandbox);
        } catch (Exception e) {
            log.warn("[finishSandboxExecution][助手消息({}) 沙箱实例({}) 本轮执行收尾失败]", messageId, sandbox.getInstanceId(), e);
        }
    }

    /**
     * 同步执行子 Agent：在上层的工具线程执行，持有子会话 assistant 消息的执行锁，结果按普通回复回填，并可按消息编号续传
     *
     * 运行上下文挂在上层回复之下：上层停止时随之停止；不经任务队列，没有排队与接管
     *
     * @param parent    上层回复的工具上下文
     * @param messageId 子会话的 assistant 消息编号
     * @param agentId   子 Agent 编号
     * @param sessionId 子会话编号
     * @param content   交给子 Agent 的任务
     * @return 子会话的 assistant 消息（已回填终态）
     */
    public AiSessionMessageDO runSubAgent(AiToolContext parent, Long messageId, Long agentId, Long sessionId, String content) {
        // 1. 取得执行锁：刚创建的占位不会被其他执行方持有
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            throw new IllegalStateException("子 Agent 消息(" + messageId + ") 正在执行");
        }
        long ownerThreadId = Thread.currentThread().getId();
        try {
            // 2. 工具线程没有租户上下文：按上层的租户执行，与 worker 一致
            RunContext parentContext = runContexts.get(parent.getMessageId());
            return TenantUtils.execute(parent.getTenantId(), () -> {
                if (parentContext != null) {
                    runTask(messageId, agentId, sessionId, content, null, false, false, parentContext, lock, ownerThreadId);
                } else {
                    // 上层回复已结束（停止后解除了运行上下文）：不调用模型，按已停止收尾
                    log.info("[runSubAgent][助手消息({}) 上层回复({}) 已结束，子 Agent 按已停止收尾]", messageId, parent.getMessageId());
                    finishMessage(messageId, sessionId, readPartialResult(messageId), null,
                            AiSessionMessageStatusEnum.STOPPED.getStatus(), null, lock, ownerThreadId);
                }
                return sessionMessageService.getSessionMessage(messageId);
            });
        } finally {
            resultExpireTimes.remove(messageId);
            if (lock.isHeldByThread(ownerThreadId)) {
                lock.unlock();
            }
        }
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
     * 每次写入前校验执行权，失去执行权的旧持有者不再改动消息或结果流；回填先于 done，保证前端收到 done 后能读到完整消息。
     * 回填只在消息仍为生成中时生效：已被其他执行方写入终态时不覆盖，只按库里的终态补齐缺失的 error、done
     *
     * @param buffer      内容分块缓冲
     * @param result      生成结果；没有调用模型（中断接管）时为空
     * @param status      终态
     * @param errorNotice 错误提示，为空时不下发 error
     */
    private void finishMessage(Long messageId, Long sessionId, AiSessionMessagePartBuffer buffer, GenerateResult result,
                               Integer status, String errorNotice, RLock lock, long ownerThreadId) {
        // 1. 回填终态：只在消息仍为生成中时生效
        checkTaskLock(lock, ownerThreadId);
        if (!saveAssistantMessage(messageId, sessionId, buffer, result, status)) {
            // 已被其他执行方写入终态：不覆盖，按库里的终态补齐缺失的 error、done
            AiSessionMessageDO current = sessionMessageService.getSessionMessage(messageId);
            if (current != null) {
                completeTaskResult(current, lock, ownerThreadId);
            }
            return;
        }
        // 2. 下发 error：有错误提示时才发
        if (errorNotice != null) {
            checkTaskLock(lock, ownerThreadId);
            appendError(messageId, errorNotice);
        }
        // 3. 下发 done：排在回填之后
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

    /**
     * 确认任务流中的条目已处理
     */
    private void ackTask(StreamMessageId recordId) {
        getTaskStream().ack(RedisKeyConstants.SESSION_TASK_GROUP, recordId);
    }

    // ==================== 生成编排 ====================

    /**
     * 执行一次远端 A2A 的生成：把本轮提问转发给远端的 A2A 智能体，回复按正文增量下发
     *
     * 上下文由远端按 contextId（每个会话固定）维护，这里只发送本轮提问的文本；
     * 本地的模型、系统指令、工具、知识库、记忆、Hook、上下文压缩都不参与，附件不转发，也不记请求日志（没有本地模型与用量）
     *
     * @param context   运行上下文
     * @param buffer    内容分块缓冲
     * @param result    生成结果
     * @param messageId 助手消息编号
     * @param agent     远端 A2A 的 Agent
     * @param session   会话
     * @param content   用户提问内容
     * @param resumed   是否为续接、续轮：远端 A2A 没有本地的提问工具与后台子 Agent，没有可续的内容
     */
    private void generateA2a(RunContext context, AiSessionMessagePartBuffer buffer, GenerateResult result,
                             Long messageId, AiAgentDO agent, AiSessionDO session, String content, boolean resumed) {
        // 1. 模型一栏记为 a2a:{Agent 名称}，没有模型编号与用量
        result.setModel(AiA2aUtils.getModelName(agent));
        if (resumed || StrUtil.isBlank(content)) {
            log.info("[generateA2a][助手消息({}) 没有需要转发的提问，直接结束]", messageId);
            return;
        }

        // 2. 转发提问：增量在当前线程下发，停止生成时由存活检查中止，并通知远端取消任务
        AiA2aClient.send(agent.getA2aConfig(), AiA2aUtils.getContextId(session), content, delta -> {
            context.checkActive();
            buffer.appendDelta(AiSessionMessagePartTypeEnum.TEXT.getType(), delta);
        }, context::checkActive);

        // 3. 下发实际「模型」
        context.checkActive();
        appendResult(messageId, AiSessionStreamEventEnum.USAGE.getEvent(), JsonUtils.toJsonString(result.toUsage()));
    }

    /**
     * 执行一次生成：校验 Agent 与模型 → 装配长期记忆、工具 → 读取上下文视图（需要时压缩） → 流式会话 → 记录用量与请求日志
     *
     * @param context   运行上下文
     * @param buffer    内容分块缓冲
     * @param result    生成结果，失败、停止时保留已知的模型与用量
     * @param messageId 助手消息编号
     * @param agentId   Agent 编号
     * @param sessionId 会话编号
     * @param content   用户提问内容
     * @param attachmentUrls 本轮附件地址数组
     * @param continuation   是否为回答 ask_question 后的续接：上下文按会话历史还原，不追加当前提问；本轮原提问的附件按原样恢复
     * @param modelOnly      是否为根会话的续轮：上下文按会话历史还原，只追加后台子 Agent 的通知，没有当前提问
     * @param lock           执行锁
     * @param workerThreadId worker 线程编号，用于校验执行锁归属
     */
    private void generate(RunContext context, AiSessionMessagePartBuffer buffer, GenerateResult result,
                          Long messageId, Long agentId, Long sessionId, String content,
                          List<String> attachmentUrls, boolean continuation, boolean modelOnly,
                          RLock lock, long workerThreadId) {
        // 1.1 生成可能发生在其他节点，重新校验会话存在、Agent 对会话用户仍可用（开启，且公开或本人创建）
        AiSessionDO session = sessionService.getSession(sessionId);
        if (session == null) {
            throw new IllegalStateException("会话(" + sessionId + ") 不存在");
        }
        AiAgentDO agent = agentService.validateAgentUsable(agentId, session.getUserId());
        // 远端 A2A 的 Agent：把提问转发给远端，不进入本地的模型、工具、记忆编排
        if (AiAgentModeEnum.isA2a(agent.getAgentMode())) {
            generateA2a(context, buffer, result, messageId, agent, session, content, continuation || modelOnly);
            return;
        }
        // 1.2 本轮设置：取本轮的原提问（助手消息之前最近的一条 user 消息；续接时多次提问也是同一条），按它发送时的快照，
        // 之后会话改选的模型、设置不影响本轮。没有快照的存量消息：联网关闭、模型默认档位
        AiSessionMessageDO originalUserMessage = sessionMessageService.getLastUserSessionMessage(sessionId, messageId);
        boolean webSearch = originalUserMessage != null && Boolean.TRUE.equals(originalUserMessage.getWebSearch());
        String reasoningLevel = originalUserMessage != null ? originalUserMessage.getReasoningLevel() : null;
        // 1.3 模型：本轮快照的模型，没有快照时会话改选的模型优先，否则使用 Agent 的默认供应商与模型；均需开启且为对话模型
        Long modelId = originalUserMessage != null && originalUserMessage.getModelId() != null
                ? originalUserMessage.getModelId() : session.getModelId();
        AiModelDO model = modelId != null ? modelService.validateChatModel(null, modelId)
                : modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        result.setModelId(model.getId()).setModel(model.getModel());
        // 1.4 图片输入：发送时已校验；这里兜底续接恢复的原提问附件（含修复前写入的历史提问），平台不支持图片链接时按失败结束，不交给供应商客户端
        validateImageInputSupported(model, continuation && originalUserMessage != null
                ? originalUserMessage.getAttachmentUrls() : attachmentUrls);

        // 2. 系统指令：未配置时使用默认引导文案；开启长期记忆时，合入用户在该 Agent 下的记忆
        String systemPrompt = StrUtil.isNotBlank(agent.getSystemPrompt()) ? agent.getSystemPrompt().trim()
                : StrUtil.replace(aiProperties.getSession().getDefaultSystemPrompt(),
                YudaoAiProperties.Session.AGENT_NAME_PLACEHOLDER, agent.getName());
        systemPrompt = injectMemory(agent, session, systemPrompt);
        // 内容安全：Agent 开启敏感词过滤时，追加约束模型回复的系统指令（阻断、替换两种动作）
        String sensitiveWordPrompt = sensitiveWordConfigService.buildSensitiveWordPrompt(agent);
        if (StrUtil.isNotEmpty(sensitiveWordPrompt)) {
            systemPrompt = systemPrompt + "\n\n" + sensitiveWordPrompt;
        }

        // 3.1 后台子 Agent 的通知：本轮开始时读取已结束的结果，登记为 notice 分块；续轮没有读到时直接结束
        List<AiSessionMessageDO.Notice> notices = consumeNotices(buffer, sessionId, messageId);
        Msg noticeMessage = AiSubAgentUtils.buildNoticeMessage(notices);
        if (modelOnly && noticeMessage == null) {
            log.info("[generate][助手消息({}) 续轮没有待读取的后台结果，直接结束]", messageId);
            return;
        }
        // 3.2 沙箱：Agent 绑定沙箱配置时，在模型执行前确保本会话的容器就绪（首次初始化；已回收时在原实例上重建、挂回原目录）。
        // 不可用（无权、停用、工作区不可用、启动失败等）时不挂沙箱工具，并把原因告知模型，不改走其他后端；未绑定时不分配，沿用原路径
        AiSandboxRuntimeBO sandbox = null;
        if (agent.getSandboxConfigId() != null) {
            try {
                sandbox = sandboxInstanceService.ensureSandboxInitialized(session, agent);
                context.setSandbox(sandbox);
            } catch (ServiceException e) {
                // 只有「沙箱不可用」降级继续对话；其它业务异常照常抛出，按生成失败处理
                if (ObjUtil.notEqual(SANDBOX_UNAVAILABLE.getCode(), e.getCode())) {
                    throw e;
                }
                log.warn("[generate][助手消息({}) Agent({}) 异常信息({})]", messageId, agentId, e.getMessage());
                systemPrompt = systemPrompt + "\n\n" + String.format(SANDBOX_UNAVAILABLE_PROMPT, e.getMessage());
            }
        }
        // 3.3 工具：各提供方按 Agent 绑定与会话用户返回工具，并追加系统指令片段；单个提供方失败时跳过。
        // 开启子 Agent 时，每批工具执行之后读取已结束的后台结果
        Long tenantId = TenantContextHolder.getTenantId();
        AiSessionSubAgentChainRespBO chain = sessionService.getSubAgentChain(session);
        // Hook 链：按 Agent 的选择顺序加载已开启的 Hook，在本条回复的模型执行前后、每次工具执行前后调用
        AiAgentHookChain hookChain = hookService.buildAgentHookChain(agent, session.getUserId(), sessionId, messageId);
        AiToolContext toolContext = AiToolContext.builder().tenantId(tenantId)
                .userId(session.getUserId()).agent(agent).sessionId(sessionId).messageId(messageId)
                .webSearch(webSearch && agent.getWebSearchEnabled())
                .refCollector(buffer).partUpdater(buffer)
                .depth(chain.getDepth()).rootSessionId(chain.getRootSessionId())
                .noticeSource(agent.getSubAgentEnabled()
                        ? () -> pollNotices(buffer, sessionId, messageId, tenantId) : null)
                .sandbox(sandbox)
                .hookChain(hookChain)
                .toolConfirmEnabled(chain.getDepth() == 0)
                .maxIterations(ObjUtil.defaultIfNull(agent.getMaxIterations(), AiAgentDO.MAX_ITERATIONS_DEFAULT))
                .build();
        // 停止时一并中断执行工具的 Reactor 线程：只中断 worker 线程时，等待中的工具（如工作流）不会停止
        context.setToolThreads(toolContext.getToolThreads());
        List<AgentTool> toolCallbacks = new ArrayList<>();
        StringBuilder systemPromptBuilder = new StringBuilder(systemPrompt);
        for (AiToolProvider toolProvider : toolProviders) {
            try {
                List<AgentTool> providerCallbacks = toolProvider.getToolCallbacks(toolContext);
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
        // 原生工具：任务清单、工具检索由 HarnessAgent 提供，进入权限白名单，每次调用经平台闸门
        List<AiHarnessNativeTool> nativeTools = new ArrayList<>();
        if (todoWriteNativeTool.isEnabled(toolContext)) {
            nativeTools.add(todoWriteNativeTool);
            toolContext.getToolTitles().put(todoWriteNativeTool.getDisplayName(), todoWriteNativeTool.getTitle());
        }
        toolContext.getDeferredToolNames().retainAll(convertList(toolCallbacks, AgentTool::getName));
        if (!toolContext.getDeferredToolNames().isEmpty()) {
            nativeTools.add(AiMcpToolSearchNativeTool.INSTANCE);
        }
        // 3.4 续接：先执行用户已允许的工具，结果写回原确认，由下面的上下文视图按原 tool call 回放给模型
        if (continuation) {
            executeApprovedTool(context, messageId, sessionId, originalUserMessage, toolCallbacks, toolContext,
                    lock, workerThreadId);
        }

        // 4.1 当前提问：先于上下文视图构建，它和系统指令、工具定义一起占用模型的输入上限。
        // 续接时没有当前提问：原提问与带回答的 tool call 都在会话历史的末尾（最新一轮），由上下文视图还原
        // Hook：模型执行前，可以改写系统指令
        String systemMessage = hookChain.beforeModel(systemPromptBuilder.toString(), content);
        boolean historyOnly = continuation || modelOnly;
        Msg userMessage = historyOnly ? null : buildUserMessage(content, attachmentUrls);
        Msg attachmentMessage = historyOnly ? null : buildAttachmentUserMessage(attachmentUrls);
        // 4.2 上下文视图：最新摘要 + 覆盖边界之后的原文。主动压缩在首个对话请求之前，达到阈值才尝试；
        // 同一轮合计最多发起一次摘要调用，由运行上下文记录：没有真正发起调用的不算（没有进入压缩阶段、调用前的准备失败），之后仍可补救
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        // 压缩开关只控制是否生成新的摘要：关闭后，已有的摘要仍参与上下文视图
        boolean compactionEnabled = Boolean.TRUE.equals(aiProperties.getSession().getCompaction().getEnabled())
                && agent.getCompactionEnabled();
        // 本轮的输出预留：对话请求的最大 Token 数。上下文窗口是输入、输出共用的，输入预算要把它扣掉
        Integer maxTokens = resolveMaxTokens(agent, model);
        long noticeChars = noticeMessage != null ? StrUtil.length(AiChatUtils.getText(noticeMessage)) : 0;
        AiSessionCompactor.View view = sessionCompactor.loadView(sessionId, messageId, model, maxTokens,
                getPromptOverheadChars(systemMessage, userMessage, attachmentMessage, toolCallbacks,
                        toolContext.getDeferredToolNames(), nativeTools) + noticeChars);
        view.setCompactionConfig(agent.getCompactionConfig());
        // 4.3 续接：从本轮的原提问恢复附件，回放时替换历史里的原提问（最近一轮始终在视图里，即视图中最后一条 user 消息），见 buildMessages。
        // 原提问的正文已按历史计入视图，这里只把附件正文计入固定占用，按已有算法重算历史预算；压缩后重读视图沿用这个预算
        if (continuation) {
            if (originalUserMessage != null && CollUtil.isNotEmpty(originalUserMessage.getAttachmentUrls())) {
                userMessage = buildUserMessage(AiSessionUtils.getText(originalUserMessage.getParts()),
                        originalUserMessage.getAttachmentUrls());
                attachmentMessage = buildAttachmentUserMessage(originalUserMessage.getAttachmentUrls());
                view.setHistoryMaxTokens(sessionCompactor.resolveHistoryMaxTokens(model, maxTokens,
                        getPromptOverheadChars(systemMessage, null, attachmentMessage, toolCallbacks,
                                toolContext.getDeferredToolNames(), nativeTools) + noticeChars));
            }
        }
        // 4.4 续接走 OpenAI Responses（官方端点、Azure v1）时，本轮同一模型连续暂停保存的输出项（之前已执行完的工具批次）按原顺序回放，
        // 并计入视图的估算；本次回复也按 Responses 记录已执行完的工具批次，见 AiSessionAgentMiddleware。其它路由按原 tool call 回放
        Model chatModel = modelService.getChatModel(model.getId(), sessionId);
        boolean responsesRoute = chatModel instanceof OpenAiResponsesDelegateChatModel;
        toolContext.getResponsesRoute().set(responsesRoute);
        view.setResponsesReplayModelId(continuation && responsesRoute ? model.getId() : null);
        // 思考参数：走 Responses 时，已保存的配置（例如供应商改为官方端点之前保存的）可能有 Responses 发不出的键，
        // 在调用摘要、对话模型之前以具体参数提示结束，不静默丢弃，见 buildFailedNotice
        Map<String, Object> reasoningOptions = resolveReasoningOptions(model, reasoningLevel);
        if (responsesRoute) {
            AiReasoningUtils.validateResponsesReasoningOptions(null, reasoningOptions);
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

        // 5. 模型参数：思考参数随本次请求的 GenerateOptions 发送；供应商请求 Header 的 {session} 占位符替换为会话编号。
        // 工具由 HarnessAgent 的 Toolkit 带给模型，工具所需的上下文在装配时已绑定到各工具实例
        GenerateOptions chatOptions = AiChatUtils.buildGenerateOptions(platform,
                model.getModel(), ObjUtil.defaultIfNull(agent.getTemperature(), model.getTemperature()),
                maxTokens, reasoningOptions, model.getTopP(), model.getTopK());

        // 6. 流式会话。首个对话请求被供应商明确拒为输入超窗时，补救压缩一次，并在同一占位上重发一次。
        // 本次输入只有新内容（通知、当前提问、附件），之前的消息作为历史预置进 HarnessAgent 的内存状态
        int inputCount = getInputMessageCount(noticeMessage, userMessage, attachmentMessage, continuation);
        try {
            streamChat(context, buffer, result, toolContext, messageId, agentId, session, model, chatModel,
                    systemMessage, buildMessages(view, noticeMessage, userMessage, attachmentMessage, continuation),
                    inputCount, toolCallbacks, nativeTools, chatOptions);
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
                        systemMessage, buildMessages(compactedView, noticeMessage, userMessage, attachmentMessage,
                                continuation), inputCount, toolCallbacks, nativeTools, chatOptions);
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
    private Msg pollNotices(AiSessionMessagePartBuffer buffer, Long sessionId, Long messageId, Long tenantId) {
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
     *
     * @param deferredToolNames 延迟加载的工具名：不随请求发送，检索到之后才可见，不计入
     * @param nativeTools       启用的原生工具：随请求发送，按原生定义各计一次
     */
    static long getPromptOverheadChars(String systemMessage, Msg userMessage, Msg attachmentMessage,
                                       List<AgentTool> toolCallbacks, Collection<String> deferredToolNames,
                                       List<AiHarnessNativeTool> nativeTools) {
        // 1. 系统指令、当前提问：续接时没有当前提问
        long chars = StrUtil.length(systemMessage)
                + (userMessage != null ? StrUtil.length(AiChatUtils.getText(userMessage)) : 0);
        // 2. 附件正文：没有附件时为空
        if (attachmentMessage != null) {
            chars += StrUtil.length(AiChatUtils.getText(attachmentMessage));
        }
        // 3. 平台工具定义：名称、描述、入参结构都会随请求发给模型；延迟加载的工具不随请求发送
        for (AgentTool toolCallback : toolCallbacks) {
            if (!deferredToolNames.contains(toolCallback.getName())) {
                chars += getToolDefinitionChars(toolCallback);
            }
        }
        // 4. 原生工具定义：启用时的 todo_write、有延迟加载工具时的 tool_search
        for (AiHarnessNativeTool nativeTool : nativeTools) {
            if (AiTodoWriteNativeTool.NAME.equals(nativeTool.getName())) {
                chars += getToolDefinitionChars(AiTodoWriteNativeTool.DEFINITION);
            } else if (ToolSearchTool.NAME.equals(nativeTool.getName())) {
                chars += getToolDefinitionChars(AiMcpToolSearchNativeTool.DEFINITION);
            }
        }
        return chars;
    }

    private static long getToolDefinitionChars(AgentTool tool) {
        return StrUtil.length(tool.getName()) + StrUtil.length(tool.getDescription())
                + StrUtil.length(JsonUtils.toJsonString(tool.getParameters()));
    }

    /**
     * 构建发给模型的消息：上下文视图（摘要、原文） + 后台子 Agent 通知 + 当前提问（只加一次） + 附件；
     * 系统指令不在其中，由 HarnessAgent 的 sysPrompt 带上
     *
     * 续接时没有当前提问：userMessage 是恢复了附件的本轮原提问，替换历史里的原提问（视图中最后一条 user 消息，之后只有助手消息），
     * 附件消息紧随其后，都在原 tool call 与工具结果之前；原提问没有附件时为空，历史原样回放。
     * 通知排在历史之后：续接时在原 tool call 与工具结果之后，先接上原工具结果；新一轮时在当前提问之前；续轮时只有通知
     */
    private List<Msg> buildMessages(AiSessionCompactor.View view, Msg noticeMessage,
                                    Msg userMessage, Msg attachmentMessage, boolean continuation) {
        List<Msg> messages = new ArrayList<>(sessionCompactor.buildHistoryMessages(view));
        // 1. 续接：在原位置替换原提问，附件紧随其后；通知追加在最后
        if (continuation) {
            int index = getLastUserMessageIndex(messages);
            if (userMessage != null && index >= 0) {
                messages.set(index, userMessage);
                if (attachmentMessage != null) {
                    messages.add(index + 1, attachmentMessage);
                }
            }
            if (noticeMessage != null) {
                messages.add(noticeMessage);
            }
            return messages;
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
        return messages;
    }

    /**
     * 获得消息列表中最后一条 user 消息的下标：工具结果、回放的后台子 Agent 通知不是用户提问；没有时返回 -1
     */
    private static int getLastUserMessageIndex(List<Msg> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getRole() == MsgRole.USER && !AiSubAgentUtils.isNoticeMessage(messages.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 本次输入的消息数：{@link #buildMessages} 追加在末尾的新内容，其余消息是预置进 HarnessAgent 状态的历史。
     * 续接时原提问与附件在历史里原位替换，只有通知是新内容；续轮只有通知；新一轮是通知、当前提问、附件
     */
    static int getInputMessageCount(Msg noticeMessage, Msg userMessage, Msg attachmentMessage, boolean continuation) {
        int count = noticeMessage != null ? 1 : 0;
        if (!continuation) {
            count += (userMessage != null ? 1 : 0) + (attachmentMessage != null ? 1 : 0);
        }
        return count;
    }

    /**
     * 流式会话一次：每次对话请求写一行请求日志，biz_id 指向助手消息，并记录 Agent 与会话维度；助手消息记录最近一次的请求编号。
     * 用量、响应元数据由 {@link AiRequestLogModel} 按每一轮原生模型调用采集
     *
     * 工具循环交给 AgentScope 的 {@link HarnessAgent}（{@link AiHarnessAgentFactory} 构建）：工具注册到本次回复的 Toolkit，
     * 同一批工具按模型给出的顺序逐个执行，原生工具与平台工具都经 {@link AiHarnessToolInterceptor} 逐次进入平台闸门；
     * {@link AiSessionAgentMiddleware} 在每批工具之后接入平台规则：工具抛出未处理的异常时整条回复失败，
     * ask_question 登记提问后请求停止、本轮按成功收尾，并读取后台子 Agent 的通知。
     * 框架状态只在本次调用内有效：历史预置进新建的内存存储，本次输入只有新内容，结束即丢弃
     *
     * @param messages   发给模型的消息：历史 + 本次输入
     * @param inputCount 末尾属于本次输入的消息数
     */
    private void streamChat(RunContext context, AiSessionMessagePartBuffer buffer, GenerateResult result,
                            AiToolContext toolContext, Long messageId, Long agentId, AiSessionDO session, AiModelDO model,
                            Model chatModel, String systemPrompt, List<Msg> messages, int inputCount,
                            List<AgentTool> toolCallbacks, List<AiHarnessNativeTool> nativeTools,
                            GenerateOptions chatOptions) {
        String requestId = IdUtil.fastSimpleUUID();
        result.setRequestId(requestId);
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(requestId, session.getUserId(),
                AiRequestLogBizTypeEnum.CHAT, messageId, model).setAgentId(agentId)
                // 子 Agent 的请求按根会话记录：会话数按根会话去重，biz_id 仍指向子会话的助手消息，可追溯
                .setSessionId(ObjUtil.defaultIfNull(toolContext.getRootSessionId(), session.getId()));
        // 增量在模型的原生 chunk 上按到达顺序写入，不从 HarnessAgent 的事件流写入：工具在本轮模型流结束之后才执行，
        // 这样工具分块不会排到本轮正文之前，提问中断时已到达的正文也不会丢失
        AiRequestLogModel requestLogModel = new AiRequestLogModel(chatModel, requestLogService, requestLog, chunk -> {
            // 停止后不再写入增量：已收到停止时，当前分块不追加到消息
            context.checkActive();
            buffer.appendDelta(AiSessionMessagePartTypeEnum.REASONING.getType(),
                    AiChatUtils.getChatResponseReasoningContent(chunk));
            buffer.appendDelta(AiSessionMessagePartTypeEnum.TEXT.getType(), AiChatUtils.getChatResponseContent(chunk));
        });
        AiRequestLogStatusEnum logStatus = AiRequestLogStatusEnum.FAIL;
        Throwable logError = null;
        HarnessAgent harnessAgent = null;
        try {
            context.checkActive();
            int maxCallsPerReply = aiProperties.getSession().getTool().getMaxCallsPerReply();
            AiHarnessAgentFactory.Spec spec = new AiHarnessAgentFactory.Spec().setName(HARNESS_AGENT_NAME)
                    .setSysPrompt(systemPrompt).setModel(requestLogModel).setGenerateOptions(chatOptions)
                    .setTools(toolCallbacks).setNativeToolNames(convertList(nativeTools, AiHarnessNativeTool::getName))
                    .setTaskListEnabled(CollUtil.contains(nativeTools, todoWriteNativeTool))
                    .setDeferredToolNames(toolContext.getDeferredToolNames())
                    .setInterceptor(new AiHarnessToolInterceptor(toolCallbacks, nativeTools, buffer, toolContext, maxCallsPerReply))
                    .setMiddlewares(Collections.singletonList(new AiSessionAgentMiddleware(toolContext)))
                    // 轮数不由 HarnessAgent 限制：工具调用次数上限由 AiToolCallbackRecorder 判定，超出后工具不再执行，
                    // 这里只留一个兜底，避免模型在上限之后无休止地请求工具
                    .setMaxIters(Math.max(maxCallsPerReply * 2, toolContext.getMaxIterations()) + HARNESS_AGENT_EXTRA_ITERS)
                    .setHistory(new ArrayList<>(messages.subList(0, messages.size() - inputCount)))
                    .setUserId(String.valueOf(session.getUserId())).setSessionId(String.valueOf(session.getId()));
            harnessAgent = AiHarnessAgentFactory.build(spec);
            Flux<AgentEvent> events = harnessAgent.streamEvents(
                    new ArrayList<>(messages.subList(messages.size() - inputCount, messages.size())),
                    AiHarnessAgentFactory.buildRuntimeContext(spec));
            for (AgentEvent ignored : events.toIterable()) {
                // 消费线程只等待结束、检查停止
                context.checkActive();
            }
            // ask_question 已登记提问并随分块保存：中间件已请求停止，本轮按成功收尾，等用户回答后续接
            if (toolContext.isAskPending() && buffer.hasPendingAsk()) {
                log.info("[streamChat][助手消息({}) 已向用户提问，本轮结束等待回答]", messageId);
            }
            logStatus = AiRequestLogStatusEnum.SUCCESS;
        } catch (CancellationException e) {
            logStatus = AiRequestLogStatusEnum.CANCEL;
            throw e;
        } catch (RuntimeException e) {
            // 停止时中断模型线程，异常类型不确定，按运行上下文判定
            if (context.isStopped()) {
                logStatus = AiRequestLogStatusEnum.CANCEL;
                throw e;
            }
            logError = e;
            throw e;
        } finally {
            // 先关闭采集：停止时上游可能仍在 Reactor 线程返回 chunk，关闭后不再写入；同锁保证已采集的用量在 worker 线程可见
            requestLogModel.close();
            if (harnessAgent != null) {
                try {
                    harnessAgent.close();
                } catch (RuntimeException closeException) {
                    log.warn("[streamChat][助手消息({}) 关闭 HarnessAgent 异常]", messageId, closeException);
                }
            }
            result.setInputTokens(requestLog.getInputTokens()).setOutputTokens(requestLog.getOutputTokens())
                    .setTotalTokens(requestLog.getTotalTokens());
            createRequestLogAsync(requestLog, logStatus, logError);
        }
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
        context.checkActive();
        return summary != null ? sessionCompactor.reloadView(view) : null;
    }

    /**
     * 离开压缩阶段：只处理自己写入的标记
     *
     * 1. 标记没有被改动：释放
     * 2. 标记被追加了停止后缀（压缩期间收到用户的停止）：改写为停止意图，过期时间与普通的停止意图一致；
     *    改写与过期时间在同一条原子命令里
     *
     * 3. 两种取值都不是（标记已过期或被改动）：已是普通的停止意图时按停止处理；
     *    否则无法确认压缩期间有没有收到停止，抛出异常，本轮按失败收尾
     *
     * Redis 异常时原样抛出：调用方无法确认有没有收到停止，不能当作没有收到而继续
     *
     * @return 压缩期间是否收到了用户的停止
     */
    private boolean exitCompactionPhase(Long messageId, RBucket<String> stopBucket, String phaseValue) {
        if (stopBucket.compareAndSet(phaseValue, null)) {
            return false;
        }
        if (compareAndSetStopValue(messageId, phaseValue + STOP_VALUE_COMPACTING_STOP_SUFFIX, STOP_VALUE_REQUESTED,
                Duration.ofSeconds(aiProperties.getSession().getStream().getTtlSeconds()))) {
            return true;
        }
        if (STOP_VALUE_REQUESTED.equals(stopBucket.get())) {
            return true;
        }
        throw new IllegalStateException("压缩阶段标记已丢失，无法确认是否收到停止");
    }

    /**
     * 停止标记的“比较并替换 + 过期时间”：一条 Lua 原子执行，不会出现改写成功但没有过期时间的中间状态
     *
     * 不用 {@code RBucket#compareAndSet(CompareAndSetArgs)}：Redisson 4.8.0 的该实现按未映射的名字操作键，
     * 配置了 NameMapper（键前缀）时比较的不是同一个键、恒返回 false；RScript 会对 keys 做映射
     */
    private boolean compareAndSetStopValue(Long messageId, String expected, String value, Duration ttl) {
        Boolean updated = redissonClient.getScript(StringCodec.INSTANCE).eval(RScript.Mode.READ_WRITE,
                STOP_VALUE_COMPARE_AND_SET_SCRIPT, RScript.ReturnType.BOOLEAN,
                ImmutableList.of(String.format(RedisKeyConstants.SESSION_STOP, messageId)), expected, value, String.valueOf(ttl.toMillis()));
        return Boolean.TRUE.equals(updated);
    }

    /**
     * 压缩阶段标记的过期时间：摘要调用超时 + 缓冲，worker 异常退出后自动释放
     */
    private Duration getCompactionPhaseTtl() {
        return Duration.ofMillis(aiProperties.getSession().getCompaction().getTimeoutMs() + COMPACTION_PHASE_BUFFER_MILLIS);
    }

    /**
     * 进入压缩阶段：写入本次压缩的唯一标记
     *
     * 只用 NX 写入，写入成功才算进入。写入失败时按键的当前取值处理：停止意图先到则不压缩，按已停止收尾；
     * 读取为空说明刚被释放或过期，重试写入；是其他执行方残留的标记时不抢占，由它自己释放或过期
     *
     * @return 本次压缩的标记取值，退出时只按它释放；没有写入（其他执行方的标记仍在，或重试用尽）时返回 null，本次不压缩
     */
    private String enterCompactionPhase(RunContext context, Long messageId, RBucket<String> stopBucket) {
        String phaseValue = STOP_VALUE_COMPACTING_PREFIX + IdUtil.fastSimpleUUID();
        Duration phaseTtl = getCompactionPhaseTtl();
        for (int i = 0; i < STOP_VALUE_SET_MAX_ATTEMPTS; i++) {
            if (stopBucket.setIfAbsent(phaseValue, phaseTtl)) {
                return phaseValue;
            }
            String value = stopBucket.get();
            if (STOP_VALUE_REQUESTED.equals(value)) {
                context.cancel(TERMINATED_NOTICE);
                context.checkActive();
            }
            if (value != null) {
                return null;
            }
        }
        return null;
    }

    /**
     * 追加上下文压缩事件：写入前校验生成仍在进行、执行权仍属于原 worker
     *
     * @param summaryMessageId 摘要消息编号，只在摘要成功落库的 finished 事件中有值
     */
    private void appendCompaction(RunContext context, RLock lock, long workerThreadId, Long messageId,
                                  String status, Long summaryMessageId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);
        if (summaryMessageId != null) {
            data.put("summaryMessageId", String.valueOf(summaryMessageId));
        }
        synchronized (context) {
            context.checkActive();
            checkTaskLock(lock, workerThreadId);
            appendResult(messageId, AiSessionStreamEventEnum.COMPACTION.getEvent(), JsonUtils.toJsonString(data));
        }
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
     * 校验模型的平台能接收图片附件：图片按 URL 直传给供应商（见 {@link #buildUserMessage}），不下载、不转 Base64
     *
     * 发送时在落库用户消息之前调用（{@code AiSessionMessageServiceImpl#createRoundMessages}），拒绝时不留下本轮消息
     *
     * @param model          对话模型
     * @param attachmentUrls 附件地址数组
     */
    public static void validateImageInputSupported(AiModelDO model, List<String> attachmentUrls) {
        // TODO @yunai：【AgentScope / Ollama】图片输入（F-11 一级）未支持，带图片的提问在发送时拒绝：
        //  1. 缺少的行为：Ollama 的对话模型无法按链接接收图片附件
        //  2. 已知原因：本制品按 URL 直传图片，不下载、不转 Base64；AgentScope 2.1.0-preview-20261202 的 Ollama 扩展
        //  （OllamaMediaConverter#convertImageBlockToBase64）遇到 URLSource 会由服务端下载并转 Base64，下载失败时只记日志、丢弃图片照常发送；
        //  Ollama 的 /api/chat 也只收 Base64 图片
        //  3. 后续验证方向：确认是否允许由服务端读取图片并转 Base64（需要限制来源地址与大小），或 Ollama、AgentScope 后续版本是否支持图片 URL
        if (!AiPlatformEnum.OLLAMA.getPlatform().equals(model.getPlatform())
                || !CollUtil.contains(attachmentUrls, AiSessionStreamRuntime::isImageAttachment)) {
            return;
        }
        throw exception(SESSION_MESSAGE_IMAGE_URL_NOT_SUPPORTED, AiPlatformEnum.OLLAMA.getName());
    }

    /**
     * 构建当前提问：图片附件以 URL 作为 {@link ImageBlock} 与文本放在同一条消息，由供应商读取
     */
    private Msg buildUserMessage(String content, List<String> attachmentUrls) {
        List<ContentBlock> blocks = new ArrayList<>();
        blocks.add(TextBlock.builder().text(StrUtil.nullToEmpty(content)).build());
        for (String url : CollUtil.emptyIfNull(attachmentUrls)) {
            if (isImageAttachment(url)) {
                blocks.add(ImageBlock.builder().source(URLSource.builder().url(url)
                        .mimeType(AiFileTypeUtils.getMineType(getAttachmentFileName(url))).build()).build());
            }
        }
        if (blocks.size() == 1) {
            return AiChatUtils.buildUserMsg(content);
        }
        return Msg.builder().role(MsgRole.USER).name("user").content(blocks).build();
    }

    /**
     * 构建附件消息：非图片附件读取为文本，使用 Attachment 标签包裹；单个附件读取失败时跳过。图片只走 {@link ImageBlock}，不转为文本
     */
    private Msg buildAttachmentUserMessage(List<String> attachmentUrls) {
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
        return AiChatUtils.buildUserMsg(String.format(ATTACHMENT_USER_MESSAGE_TEMPLATE, attachments));
    }

    /**
     * 附件是否为图片：按文件名推断类型
     */
    private static boolean isImageAttachment(String url) {
        return AiFileTypeUtils.isImage(AiFileTypeUtils.getMineType(getAttachmentFileName(url)));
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
        if (!agent.getMemoryEnabled()) {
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
     *
     * @return 是否回填成功；消息已不在生成中（其他执行方已写入终态）时不改动，返回 false
     */
    private boolean saveAssistantMessage(Long messageId, Long sessionId, AiSessionMessagePartBuffer buffer,
                                      GenerateResult result, Integer status) {
        AiSessionMessageDO updateObj = new AiSessionMessageDO().setId(messageId)
                .setParts(buffer.getParts()).setChunkIds(buffer.getChunkIds()).setWebSearchPages(buffer.getWebPages())
                .setStatus(status);
        if (result != null) {
            updateObj.setModelId(result.getModelId()).setModel(result.getModel()).setRequestId(result.getRequestId())
                    .setInputTokens(result.getInputTokens()).setOutputTokens(result.getOutputTokens())
                    .setTotalTokens(result.getTotalTokens());
        }
        if (!sessionMessageService.updateGeneratingAssistantMessage(updateObj)) {
            return false;
        }
        if (sessionId != null) {
            sessionService.touchSession(sessionId);
        }
        return true;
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
     * 转发一条回复后结束的连接：见 {@link #streamResult(SseEmitter, Long, String, Long, boolean, AtomicBoolean)}
     *
     * @param lostCheck 是否检查任务丢失，见 {@link #open(Long, String, boolean)}
     * @return 是否需要主动完成连接；断开、超时回调或发送失败时由 Servlet 容器完成清理
     */
    private boolean streamResult(SseEmitter emitter, Long messageId, String lastEventId, Long tenantId, boolean lostCheck) {
        // 客户端断开、完成、超时时置取消标志，终止转发循环
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> cancelled.set(true));
        emitter.onError(e -> cancelled.set(true));
        streamResult(emitter, messageId, lastEventId, tenantId, lostCheck, cancelled);
        return !cancelled.get();
    }

    /**
     * SSE 转发主循环：先下发 stream 事件告知结果流标识；随后按条目实时下发，事件编号为结果流条目编号；
     * 空闲时下发 ping 心跳；遇到终态、超时、客户端断开、Redis 连续读取失败时退出
     *
     * 不注册连接回调（同一连接只能注册一次），由调用方注册并置取消标志：跟随会话的连接会先后转发多条回复
     *
     * @param lostCheck 是否检查任务丢失，见 {@link #open(Long, String, boolean)}
     * @param cancelled 取消标志：客户端断开、完成、超时时置位；发送失败时由本方法置位
     * @return 是否已下发终态（done、error）；超时、读取失败、取消时为 false
     */
    private boolean streamResult(SseEmitter emitter, Long messageId, String lastEventId, Long tenantId, boolean lostCheck,
                                 AtomicBoolean cancelled) {
        // 1. 先下发 stream 事件，告知前端结果流标识（助手消息编号），用于断线续传
        StreamMessageId fromId = parseStreamMessageId(lastEventId);
        long startTime = System.currentTimeMillis();
        long timeoutMs = aiProperties.getSession().getStream().getTimeoutMs();
        long deadline = startTime + timeoutMs;
        long lostCheckTime = startTime + Math.max(timeoutMs - LOST_CHECK_ADVANCE_MILLIS, 0);
        boolean lostChecked = !lostCheck;
        int errorCount = 0;
        sendEvent(emitter, AiSessionStreamEventEnum.STREAM.getEvent(), JsonUtils.toJsonString(String.valueOf(messageId)),
                null, cancelled);

        // 2. 循环读取结果流并转发，直到终态、超时或取消
        while (!cancelled.get()) {
            // 2.1 超过单连接最长时长，结束转发
            if (System.currentTimeMillis() > deadline) {
                log.warn("[streamResult][助手消息({}) 会话流转发超时]", messageId);
                return false;
            }
            // 2.2 从上次位置之后阻塞读取；读取失败时容错重试，连续失败达到阈值才中断，客户端可再续传
            Map<StreamMessageId, Map<String, String>> records;
            try {
                records = getResultStream(messageId).read(StreamReadArgs.greaterThan(fromId)
                        .count(READ_BATCH_SIZE).timeout(Duration.ofMillis(READ_BLOCK_MILLIS)));
            } catch (Exception e) {
                log.warn("[streamResult][助手消息({}) 会话流读取异常]", messageId, e);
                if (++errorCount >= READ_ERROR_MAX_COUNT) {
                    return false;
                }
                ThreadUtil.sleep(READ_ERROR_BACKOFF_MILLIS);
                continue;
            }
            errorCount = 0;
            // 2.3 阻塞窗口内无新条目时，下发空闲心跳，防止网关、浏览器因长时间无数据断开
            if (MapUtil.isEmpty(records)) {
                // 临近连接超时，结果流仍不存在：任务丢失（投递失败、worker 回填失败、结果流已过期等），
                // 回写失败并下发 error 终态，避免消息永远停在生成中、前端反复续传；任务仍在排队时不算丢失，见 failLostMessage
                if (!lostChecked && System.currentTimeMillis() >= lostCheckTime) {
                    lostChecked = true;
                    if (!getResultStream(messageId).isExists() && failLostMessage(messageId, tenantId)) {
                        log.warn("[streamResult][助手消息({}) 结果流不存在，判定生成任务丢失]", messageId);
                        sendEvent(emitter, AiSessionStreamEventEnum.ERROR.getEvent(), JsonUtils.toJsonString(LOST_MESSAGE),
                                null, cancelled);
                        return true;
                    }
                }
                sendEvent(emitter, AiSessionStreamEventEnum.PING.getEvent(), EMPTY_DATA, null, cancelled);
                continue;
            }
            // 2.4 按条目编号顺序下发（Redisson 返回的 Map 有序），事件编号为条目编号；遇到终态结束
            for (Map.Entry<StreamMessageId, Map<String, String>> record : records.entrySet()) {
                fromId = record.getKey();
                String type = record.getValue().get(FIELD_TYPE);
                sendEvent(emitter, type, record.getValue().get(FIELD_DATA), fromId.toString(), cancelled);
                if (AiSessionStreamEventEnum.isTerminal(type)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 跟随会话的连接：同一连接同时只转发一条回复，转发、复查期间再被触发时记下，结束后再复查一次；
     * 等待期间不占线程，由 {@link AiSessionEventManager} 触发
     */
    private class SessionFollower implements Runnable {

        private final SseEmitter emitter;
        private final Long sessionId;
        /**
         * 转发线程没有租户上下文，复查、判定任务丢失时使用
         */
        private final Long tenantId;
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        /**
         * 先转发的助手消息编号、续传位置：只用一次
         */
        private Long firstMessageId;
        private String firstLastEventId;
        /**
         * 上一条已转发（或已跳过）的助手消息编号：之后的回复从它往后按编号逐条找
         */
        private Long lastMessageId;
        /**
         * 是否正在转发、复查
         */
        private boolean running;
        /**
         * 转发、复查期间是否又被触发
         */
        private boolean pending;

        SessionFollower(SseEmitter emitter, Long sessionId, Long firstMessageId, String firstLastEventId, Long tenantId) {
            this.emitter = emitter;
            this.sessionId = sessionId;
            this.firstMessageId = firstMessageId;
            this.firstLastEventId = firstLastEventId;
            this.lastMessageId = firstMessageId;
            this.tenantId = tenantId;
        }

        /**
         * 触发复查：正在转发、复查时只记下，由它结束后再复查
         */
        void trigger() {
            synchronized (this) {
                if (cancelled.get()) {
                    return;
                }
                if (running) {
                    pending = true;
                    return;
                }
                running = true;
            }
            try {
                sseExecutor.execute(this);
            } catch (RejectedExecutionException e) {
                log.warn("[trigger][会话流转发并发已满，会话({})]", sessionId);
                sendErrorAndComplete(emitter, "服务繁忙，请稍后重试");
            }
        }

        @Override
        public void run() {
            try {
                // 1. 先转发指定的回复
                if (firstMessageId != null) {
                    Long messageId = firstMessageId;
                    String lastEventId = firstLastEventId;
                    firstMessageId = null;
                    firstLastEventId = null;
                    AiSessionMessageDO message = TenantUtils.execute(tenantId,
                            () -> sessionMessageService.getSessionMessage(messageId));
                    if (!forward(messageId, message == null ? null : message.getStatus(), lastEventId)) {
                        completeIfActive();
                        return;
                    }
                }
                while (true) {
                    synchronized (this) {
                        pending = false;
                    }
                    if (cancelled.get()) {
                        return;
                    }
                    // 2. 有之后的回复：转发到终态后立即找下一条（自动续轮可能已创建）；未到终态（超时、读取失败）时结束连接，由前端续传
                    AiSessionMessageDO next = getNextMessage();
                    if (next != null) {
                        if (!forward(next.getId(), next.getStatus(), null)) {
                            completeIfActive();
                            return;
                        }
                        continue;
                    }
                    // 3. 仍有后台子 Agent、或可能自动续轮：保持连接，等待触发；期间又被触发时再复查
                    boolean waiting = TenantUtils.execute(tenantId, () -> sessionService.hasPendingSubAgent(sessionId));
                    synchronized (this) {
                        if (pending) {
                            continue;
                        }
                        if (waiting) {
                            running = false;
                            return;
                        }
                    }
                    // 4. 关闭前再找一次之后的回复：续轮占位的创建、最后一条结果通知的读取，可能发生在上面两次读取之间，
                    // 此时已不再等待，但新的回复已创建（甚至已结束）
                    if (getNextMessage() != null) {
                        continue;
                    }
                    // 5. 都没有：下发 idle 后关闭，前端不再重连
                    sendEvent(emitter, AiSessionStreamEventEnum.IDLE.getEvent(), EMPTY_DATA, null, cancelled);
                    completeIfActive();
                    return;
                }
            } catch (Exception e) {
                // 只是转发异常，不改动消息状态
                log.warn("[run][会话({}) 跟随转发异常]", sessionId, e);
                sendErrorAndComplete(emitter, TRANSPORT_ERROR_MESSAGE);
            }
        }

        /**
         * 获得上一条之后的第一条助手消息，不限状态：按编号逐条转发，在两次复查之间就结束的回复也不漏
         */
        private AiSessionMessageDO getNextMessage() {
            return TenantUtils.execute(tenantId, () -> sessionMessageService.getNextAssistantMessage(sessionId, lastMessageId));
        }

        /**
         * 转发一条回复到终态
         *
         * 1. 续传位置已是终帧（已收到 done、error）：不再转发，也不阻塞等待严格晚于终帧的条目，直接接着找之后的回复
         * 2. 已结束、且结果流不存在（已过期，或投递失败等未开始执行）：不转发正文，只下发 stream 与按库里终态的 done（不带事件编号），
         *    前端照常结束这一条并回读消息列表取得内容；消息不存在时直接跳过。
         *    先读状态、再判断结果流：已结束时结果流若会写入就已写入，不会误跳过
         *
         * @param messageId   助手消息编号
         * @param status      消息状态；消息不存在时为空
         * @param lastEventId 已收到的最后一个事件编号，可为空
         * @return 是否已转发到终态或已跳过；超时、读取失败、取消时为 false
         */
        private boolean forward(Long messageId, Integer status, String lastEventId) {
            lastMessageId = messageId;
            if (StrUtil.isNotBlank(lastEventId) && isTerminalEventId(messageId, lastEventId)) {
                return true;
            }
            if ((status == null || !AiSessionMessageStatusEnum.isGenerating(status)) && !isResultStreamExists(messageId)) {
                if (status != null) {
                    sendEvent(emitter, AiSessionStreamEventEnum.STREAM.getEvent(), JsonUtils.toJsonString(String.valueOf(messageId)),
                            null, cancelled);
                    sendEvent(emitter, AiSessionStreamEventEnum.DONE.getEvent(),
                            JsonUtils.toJsonString(MapUtil.of("status", status)), null, cancelled);
                }
                return !cancelled.get();
            }
            return streamResult(emitter, messageId, lastEventId, tenantId, true, cancelled);
        }

        /**
         * 判断事件编号是否为结果流的终帧（最后一条，且为 done、error）
         */
        private boolean isTerminalEventId(Long messageId, String eventId) {
            Map<StreamMessageId, Map<String, String>> last = getResultStream(messageId)
                    .rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1));
            if (MapUtil.isEmpty(last)) {
                return false;
            }
            Map.Entry<StreamMessageId, Map<String, String>> entry = CollUtil.getFirst(last.entrySet());
            return entry.getKey().equals(parseStreamMessageId(eventId))
                    && AiSessionStreamEventEnum.isTerminal(entry.getValue().get(FIELD_TYPE));
        }

        /**
         * 结束连接：发送失败、客户端断开时由 Servlet 容器清理，不能再次 complete
         */
        private void completeIfActive() {
            if (!cancelled.get()) {
                emitter.complete();
            }
        }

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
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.SESSION_TASK_LOCK, messageId));
        if (!lock.tryLock()) {
            return false;
        }
        try {
            if (getResultStream(messageId).isExists()) {
                return false;
            }
            action.run();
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

    /**
     * 下发 error 事件并结束 SSE；客户端已断开时不再处理
     */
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

    /**
     * 获得生成任务流
     */
    private RStream<String, String> getTaskStream() {
        return redissonClient.getStream(RedisKeyConstants.SESSION_TASK_STREAM, StringCodec.INSTANCE);
    }

    /**
     * 获得助手消息的结果流
     */
    private RStream<String, String> getResultStream(Long messageId) {
        return redissonClient.getStream(String.format(RedisKeyConstants.SESSION_RESULT_STREAM, messageId), StringCodec.INSTANCE);
    }

    /**
     * 获得助手消息的停止标记
     */
    private RBucket<String> getStopBucket(Long messageId) {
        return redissonClient.getBucket(String.format(RedisKeyConstants.SESSION_STOP, messageId), StringCodec.INSTANCE);
    }

    /**
     * 续接时执行用户已允许的工具：暂停时随分块保存在上一条助手消息的确认上，结果写回该确认，由上下文视图按原 tool call 回放给模型
     *
     * 1. 只执行一次：先在短事务内认领（锁行重读，核验续接占位、原 tool call、执行权后登记开始执行的时间），提交之后才执行；
     *    认领不到时（重复投递、接管、并发的执行方已认领）不再执行，没有保存结果的按「结果未知」回放，不自动重跑
     * 2. 执行的目标与入参取自认领时锁内重读的确认，即用户允许的原 tool call；经工具包装执行，与模型发起的调用一样经过 Hook、
     *    展示与次数上限，不经 Toolkit，确认闸门按已允许放行，Hook 改写入参时不执行，执行过程登记在本条续接消息里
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
                                     AiSessionMessageDO originalUserMessage, List<AgentTool> toolCallbacks,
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
        AgentTool callback = CollUtil.findOne(toolCallbacks, item -> ask.getToolName().equals(item.getName()));
        if (!(callback instanceof AiToolCallbackRecorder)) {
            output = StrUtil.format(TOOL_CONFIRM_UNAVAILABLE_RESULT, ask.getToolName());
        } else {
            // 不经 Toolkit 直接调用：按原始调用组装工具参数，入参原样传给工具
            String arguments = StrUtil.blankToDefault(ask.getArguments(), "{}");
            Map<String, Object> input = AiAskQuestionUtils.parseArguments(arguments);
            ToolCallParam param = ToolCallParam.builder().input(input).toolUseBlock(ToolUseBlock.builder()
                    .id(ask.getToolCallId()).name(ask.getToolName()).input(input).content(arguments).build()).build();
            toolContext.getApprovedToolName().set(ask.getToolName());
            // 请求确认的时间：执行目标（Agent 绑定、MCP 配置）在这之后有变化时，工具不执行，见 AiMcpToolProvider
            toolContext.getApprovedConfirmTime().set(getConfirmStartTime(message.getParts()));
            try {
                output = ((AiToolCallbackRecorder) callback).call(arguments, param);
            } catch (RuntimeException e) {
                if (context.isStopped()) {
                    throw e;
                }
                // 工具故障已作为结果返回给模型：清除记录器记下的故障，不终止本条回复
                toolContext.getFatalError().compareAndSet(e, null);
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
     * 上下文过长：本轮的固定内容或历史超出实际模型的输入预算，或供应商明确以输入超窗拒绝且无法补救；按 {@link #CONTEXT_TOO_LONG_MESSAGE} 提示
     */
    static class ContextTooLongException extends RuntimeException {

        ContextTooLongException(Throwable cause) {
            super("上下文过长", cause);
        }

    }

    /**
     * 生成的运行上下文
     *
     * 停止与结束互斥，结束后迟到的停止不再中断线程。
     * 只用 Lombok 生成构造方法：各字段的读写都要持有本对象的锁（增量回调也以 synchronized (context) 与停止互斥），
     * Lombok 生成的 getter、setter 不加锁，@Synchronized 又是另一把锁，因此保留手写的 synchronized 访问方法
     */
    @RequiredArgsConstructor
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
        /**
         * 本轮是否已用掉摘要机会：发起过一次摘要调用就算，不论成败；同一轮至多一次
         */
        private boolean summaryAttempted;
        /**
         * 执行中的同步子 Agent：上层停止时随之停止
         */
        private final List<RunContext> children = new ArrayList<>();
        /**
         * 本次执行已确保就绪的沙箱：执行结束时做本轮收尾
         */
        private AiSandboxRuntimeBO sandbox;
        /**
         * 本条回复正在执行工具的线程：AgentScope 在 Reactor 线程上执行工具，停止时一并中断
         */
        private AiToolContext.ToolThreads toolThreads;

        /**
         * 挂上同步子 Agent；上层已停止、已结束时立即停止它
         */
        synchronized void addChild(RunContext child) {
            if (finished || stopNotice != null) {
                child.cancel(StrUtil.blankToDefault(stopNotice, TERMINATED_NOTICE));
                return;
            }
            children.add(child);
        }

        synchronized void removeChild(RunContext child) {
            children.remove(child);
        }

        synchronized void setSandbox(AiSandboxRuntimeBO sandbox) {
            this.sandbox = sandbox;
        }

        /**
         * 登记本条回复的工具线程；已停止时立即中断
         */
        synchronized void setToolThreads(AiToolContext.ToolThreads toolThreads) {
            this.toolThreads = toolThreads;
            if (stopNotice != null) {
                toolThreads.interrupt();
            }
        }

        /**
         * 取出并清除本次执行的沙箱，保证只收尾一次
         */
        synchronized AiSandboxRuntimeBO takeSandbox() {
            AiSandboxRuntimeBO current = sandbox;
            sandbox = null;
            return current;
        }

        synchronized void markSummaryAttempted() {
            summaryAttempted = true;
        }

        synchronized boolean isSummaryAttempted() {
            return summaryAttempted;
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
            if (toolThreads != null) {
                toolThreads.interrupt();
            }
            children.forEach(child -> child.cancel(notice));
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
