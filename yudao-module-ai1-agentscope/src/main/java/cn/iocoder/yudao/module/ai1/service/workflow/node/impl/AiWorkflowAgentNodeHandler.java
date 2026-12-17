package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.model.AiRequestLogModel;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionAgentMiddleware;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowStructuredOutputParser;
import cn.iocoder.yudao.module.ai1.tool.AiToolExecutionException;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiHarnessAgentFactory;
import cn.iocoder.yudao.module.ai1.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai1.tool.AiHarnessToolInterceptor;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.harness.agent.HarnessAgent;
import reactor.core.publisher.Mono;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.tool.knowledge.AiKnowledgeSearchToolProvider;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolProvider;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolSearchNativeTool;
import cn.iocoder.yudao.module.ai1.tool.skill.AiSkillToolProvider;
import cn.iocoder.yudao.module.ai1.tool.websearch.AiWebSearchToolProvider;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「Agent」节点处理器：以发起用户的身份，用 Agent 的配置（系统指令、模型、温度、最大 Token 数、工具）非流式回答一次
 *
 * 配置：agentId、prompt、structuredOutput、timeoutSeconds；
 * 输入快照：Agent 编号、渲染后的提示、本次装配的工具名，开启结构化输出时带上 JSON Schema；
 * 输出 {"text": 回复, "usage": {promptTokens, completionTokens, totalTokens}}，
 * 开启结构化输出时多一个 "structured": 按 JSON Schema 解析出的对象，见 {@link AiWorkflowStructuredOutputParser}。
 *
 * 与会话运行时（AiSessionStreamRuntime）的关系：只复用 Agent 可用性校验、模型、系统指令、工具提供方这一层，
 * 不创建会话、不写会话消息，也不使用会话缓冲、上下文压缩、长期记忆。
 * 1. 每次执行都按发起用户复核 {@link AiAgentService#validateAgentUsable}：停用、不公开且非本人、无 Agent 管理权限时失败；
 *    租户由节点线程恢复的租户上下文隔离
 * 2. 工具：只装配知识库检索、MCP、技能读取（read_skill）、联网搜索（web_search、web_fetch）四个提供方，
 *    它们在装配和调用时都按发起用户复核资源可用性；每次执行的工具调用总次数受 yudao.ai1.session.tool.max-calls-per-reply 限制。
 *    与会话运行时一致，单个提供方装配失败（例如说 MCP 服务连不上）时跳过该提供方、不重试，Agent 仍以其余工具回答，
 *    跳过的提供方记录在输入快照的 skippedToolProviders 中，便于运行回放排查
 * 3. 联网搜索：没有输入框的联网按钮，按 Agent 的联网开关提供；全局未配置联网搜索客户端时不提供，客户端不支持读取网页时只提供 web_search。
 *    与「联网搜索」节点共用同一个全局客户端，各自独立。没有会话消息，网页来源不登记为结构化引用，
 *    来源以 Markdown 链接留在工具结果与回复正文中，输出结构不变
 * 4. 工具循环：交给 AgentScope 的 HarnessAgent（与会话共用 AiHarnessAgentFactory，内存状态）同步执行，同一批工具按模型给出的顺序逐个执行，直到模型给出回答；
 *    请求日志由包在模型外的 AiRequestLogModel 采集，按每一轮模型调用累计用量
 * 5. 暂不支持：需要用户互动的 ask_question、调用前需要用户确认的工具（提供方登记到 confirmToolNames 的不提供）、
 *    依赖会话的 todo_write、会创建子会话或后台续接的子 Agent、沙箱、长期记忆
 * 6. 不重试：工具可能有副作用
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowAgentNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 默认超时秒数：未配置 timeoutSeconds 时使用
     */
    private static final int DEFAULT_TIMEOUT_SECONDS = 120;
    /**
     * 每次执行创建的 HarnessAgent 的名称
     */
    private static final String HARNESS_AGENT_NAME = "workflow";
    /**
     * HarnessAgent 轮数兜底在「工具调用次数上限的两倍」之外额外留出的轮数
     */
    private static final int HARNESS_AGENT_EXTRA_ITERS = 8;

    /**
     * 输入快照：本次装配的工具名
     */
    static final String INPUT_TOOLS = "tools";
    /**
     * 输入快照：装配失败而跳过的工具提供方（类名），没有时不写入
     */
    static final String INPUT_SKIPPED_TOOL_PROVIDERS = "skippedToolProviders";

    @Resource
    private AiAgentService agentService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiRequestLogService requestLogService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private AiKnowledgeSearchToolProvider knowledgeSearchToolProvider;
    @Resource
    private AiMcpToolProvider mcpToolProvider;
    @Resource
    private AiSkillToolProvider skillToolProvider;
    @Resource
    private AiWebSearchToolProvider webSearchToolProvider;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.AGENT;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_AGENT_ID, config.getLong(CONFIG_AGENT_ID));
        inputs.put(CONFIG_PROMPT, AiWorkflowGraphParser.render(config.getString(CONFIG_PROMPT), context.getState()));
        inputs.put(CONFIG_STRUCTURED_OUTPUT, AiWorkflowStructuredOutputParser.getSchema(config));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        String userPrompt = (String) inputs.get(CONFIG_PROMPT);
        if (StrUtil.isBlank(userPrompt)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "输入提示渲染后为空");
        }
        // 1.1 按发起用户复核 Agent 可用：没有发起用户时不允许使用
        Long agentId = (Long) inputs.get(CONFIG_AGENT_ID);
        Long userId = context.getUserId();
        if (userId == null) {
            throw exception(AGENT_NOT_ACCESSIBLE, agentId);
        }
        AiAgentDO agent = agentService.validateAgentUsable(agentId, userId);
        if (AiAgentModeEnum.isA2a(agent.getAgentMode())) {
            throw exception(AGENT_A2A_NOT_SUPPORTED, agent.getName());
        }
        // 1.2 模型：Agent 的默认供应商与模型，需开启且为对话模型
        AiModelDO model = modelService.validateChatModel(agent.getProviderId(), agent.getModelId());
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());

        // 2. 系统指令：未配置时使用默认引导文案；不合入长期记忆
        StringBuilder systemPrompt = new StringBuilder(StrUtil.isNotBlank(agent.getSystemPrompt()) ? agent.getSystemPrompt().trim()
                : StrUtil.replace(aiProperties.getSession().getDefaultSystemPrompt(),
                YudaoAiProperties.Session.AGENT_NAME_PLACEHOLDER, agent.getName()));

        // 3. 工具：没有会话，只装配会按发起用户复核的提供方；单个提供方失败时跳过。联网搜索按 Agent 的联网开关提供。
        // 工具调用总次数用完后（同一批里超出的调用也计数），「必须使用 / 指定工具」的下一次模型请求改为「不使用」，让模型收尾
        AtomicInteger callCount = new AtomicInteger();
        AtomicBoolean stopped = new AtomicBoolean();
        int maxCalls = aiProperties.getSession().getTool().getMaxCallsPerReply();
        AiToolContext toolContext = AiToolContext.builder().tenantId(context.getTenantId())
                .userId(userId).agent(agent).webSearch(agent.getWebSearchEnabled())
                .toolBudgetExhausted(() -> callCount.get() >= maxCalls).build();
        List<AgentTool> toolCallbacks = new ArrayList<>();
        List<String> skippedToolProviders = new ArrayList<>();
        List<AiToolProvider> toolProviders = Arrays.asList(knowledgeSearchToolProvider, mcpToolProvider,
                skillToolProvider, webSearchToolProvider);
        for (AiToolProvider toolProvider : toolProviders) {
            try {
                // 需要用户确认的工具不提供：工作流里没有用户可以确认，节点也不经过会话运行时的确认门控
                List<AgentTool> providerCallbacks = filterList(toolProvider.getToolCallbacks(toolContext),
                        callback -> !toolContext.getConfirmToolNames().contains(callback.getName()));
                if (CollUtil.isEmpty(providerCallbacks)) {
                    continue;
                }
                toolCallbacks.addAll(providerCallbacks);
                String providerPrompt = toolProvider.getSystemPrompt(toolContext, providerCallbacks);
                if (StrUtil.isNotBlank(providerPrompt)) {
                    systemPrompt.append("\n\n").append(providerPrompt);
                }
            } catch (Exception ex) {
                // 跳过、不重试：权限与可用性仍由提供方在装配和每次调用时按发起用户检查
                log.warn("[execute][运行({}) Agent({}) 工具提供方({}) 装配失败，已跳过]", context.getRunId(), agentId,
                        toolProvider.getClass().getSimpleName(), ex);
                skippedToolProviders.add(ClassUtils.getUserClass(toolProvider).getSimpleName());
            }
        }
        // 开启结构化输出时，把 JSON Schema 追加到系统指令末尾
        String schema = (String) inputs.get(CONFIG_STRUCTURED_OUTPUT);
        if (schema != null) {
            systemPrompt.append("\n\n").append(AiWorkflowStructuredOutputParser.buildInstruction(schema));
        }
        List<AgentTool> limitedCallbacks = new ArrayList<>(toolCallbacks.size());
        toolCallbacks.forEach(callback -> limitedCallbacks.add(new LimitedToolCallback(callback, toolContext, callCount, maxCalls, stopped)));
        // 原生工具：MCP 工具登记了延迟加载时启用 tool_search，与平台工具共用调用次数与停止判断
        List<AiHarnessNativeTool> nativeTools = new ArrayList<>();
        toolContext.getDeferredToolNames().retainAll(convertList(toolCallbacks, AgentTool::getName));
        if (!toolContext.getDeferredToolNames().isEmpty()) {
            nativeTools.add(new LimitedNativeTool(AiMcpToolSearchNativeTool.INSTANCE, callCount, maxCalls, stopped));
        }
        Map<String, Object> resultInputs = new LinkedHashMap<>(inputs);
        resultInputs.put(INPUT_TOOLS, convertList(toolCallbacks, AgentTool::getName));
        if (!skippedToolProviders.isEmpty()) {
            resultInputs.put(INPUT_SKIPPED_TOOL_PROVIDERS, skippedToolProviders);
        }

        // 4. 构建模型参数：温度、最大 Token 数取 Agent 配置，未配置时使用模型配置；系统指令、工具由 HarnessAgent 带给模型
        GenerateOptions options = AiChatUtils.buildGenerateOptions(platform, model.getModel(),
                ObjUtil.defaultIfNull(agent.getTemperature(), model.getTemperature()), resolveMaxTokens(agent, model),
                null, model.getTopP(), model.getTopK());

        // 5. 调用模型，并记录请求日志：模型本身不执行工具，由 HarnessAgent 执行工具循环
        Model chatModel = modelService.getChatModel(model.getId());
        AiRequestLogCreateReqDTO requestLog = requestLogService.buildCreateReqDTO(IdUtil.fastUUID(), userId,
                AiRequestLogBizTypeEnum.WORKFLOW, context.getRunId(), model);
        AiRequestLogModel requestLogModel = new AiRequestLogModel(chatModel, requestLogService, requestLog);
        Msg reply;
        try {
            reply = callAgent(context, requestLogModel, systemPrompt.toString(), userPrompt, options,
                    limitedCallbacks, nativeTools, toolContext, maxCalls);
        } catch (RuntimeException ex) {
            createRequestLog(requestLogModel, requestLog, AiRequestLogStatusEnum.FAIL, ex);
            throw ex;
        } finally {
            // 结束（含超时、停止）后不再执行工具：AgentScope 的工具不在节点线程执行，感知不到节点线程的中断
            stopped.set(true);
        }
        createRequestLog(requestLogModel, requestLog, AiRequestLogStatusEnum.SUCCESS, null);

        // 6. 输出
        String text = reply != null ? StrUtil.nullToEmpty(AiChatUtils.getText(reply)) : "";
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("promptTokens", requestLog.getInputTokens());
        usage.put("completionTokens", requestLog.getOutputTokens());
        usage.put("totalTokens", requestLog.getInputTokens() != null && requestLog.getOutputTokens() != null
                ? requestLog.getInputTokens() + requestLog.getOutputTokens() : null);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TEXT, text);
        outputs.put(OUTPUT_USAGE, usage);
        if (schema != null) {
            outputs.put(OUTPUT_STRUCTURED, AiWorkflowStructuredOutputParser.parse(text, schema));
        }
        return new AiWorkflowNodeResult(resultInputs, outputs);
    }

    /**
     * 用 HarnessAgent 同步回答一次：工具注册到本次执行的 Toolkit，逐个执行
     *
     * 1. 轮数不由 HarnessAgent 限制：工具调用次数由 {@link LimitedToolCallback} 限制，超出后工具不再执行，这里只留一个兜底；
     *    次数用完后由 {@link AiSessionAgentMiddleware} 按 {@link AiToolContext#getToolChoiceStrategy()} 把强制的工具选择改为「不使用」
     * 2. {@link AiSessionAgentMiddleware} 在每批工具之后检查工具故障：有未处理的异常时以该异常结束，节点失败
     * 3. 节点超时、运行停止时节点线程被中断，等待随之结束并取消 HarnessAgent 的执行
     *
     * @return HarnessAgent 的最终回复
     */
    private Msg callAgent(AiWorkflowNodeContext context, Model chatModel, String systemPrompt, String userPrompt,
                          GenerateOptions options, List<AgentTool> toolCallbacks, List<AiHarnessNativeTool> nativeTools,
                          AiToolContext toolContext, int maxCalls) {
        // 与会话共用同一个内核工厂：没有会话历史，原生工具只有工具检索；未登记的原生工具由拦截器拒绝
        AiHarnessAgentFactory.Spec spec = new AiHarnessAgentFactory.Spec().setName(HARNESS_AGENT_NAME)
                .setSysPrompt(systemPrompt).setModel(chatModel).setGenerateOptions(options).setTools(toolCallbacks)
                .setNativeToolNames(convertList(nativeTools, AiHarnessNativeTool::getName))
                .setDeferredToolNames(toolContext.getDeferredToolNames())
                .setInterceptor(new AiHarnessToolInterceptor(toolCallbacks, nativeTools, null, toolContext, maxCalls))
                .setMiddlewares(Collections.<MiddlewareBase>singletonList(new AiSessionAgentMiddleware(toolContext)))
                .setMaxIters(maxCalls * 2 + HARNESS_AGENT_EXTRA_ITERS)
                .setUserId(String.valueOf(context.getUserId())).setSessionId(HARNESS_AGENT_NAME + "-" + context.getRunId());
        HarnessAgent harnessAgent = AiHarnessAgentFactory.build(spec);
        try {
            return harnessAgent.call(Collections.singletonList(AiChatUtils.buildUserMsg(userPrompt)),
                    AiHarnessAgentFactory.buildRuntimeContext(spec)).block();
        } finally {
            try {
                harnessAgent.close();
            } catch (RuntimeException closeException) {
                log.warn("[callAgent][运行({}) 关闭 HarnessAgent 异常]", context.getRunId(), closeException);
            }
        }
    }

    /**
     * 最大 Token 数：与会话运行时一致，取 Agent 配置与模型上限的较小值；模型上限为 0 按没有配置处理
     */
    private static Integer resolveMaxTokens(AiAgentDO agent, AiModelDO model) {
        Integer modelMaxOutputTokens = model.getMaxOutputTokens() != null && model.getMaxOutputTokens() > 0
                ? model.getMaxOutputTokens() : null;
        if (agent.getMaxTokens() == null || modelMaxOutputTokens == null) {
            return ObjUtil.defaultIfNull(agent.getMaxTokens(), modelMaxOutputTokens);
        }
        return Math.min(agent.getMaxTokens(), modelMaxOutputTokens);
    }

    /**
     * 记录请求日志：关闭计量，写入状态与错误信息；写日志失败只记录，不影响节点结果
     */
    private void createRequestLog(AiRequestLogModel requestLogModel, AiRequestLogCreateReqDTO requestLog,
                                  AiRequestLogStatusEnum status, Throwable error) {
        requestLogModel.close();
        requestLog.setStatus(status.getStatus()).setErrorMessage(error != null
                ? StrUtil.blankToDefault(error.getMessage(), error.getClass().getName()) : null);
        try {
            requestLogService.createRequestLog(requestLog);
        } catch (Exception ex) {
            // 计量失败不影响节点结果
            log.error("[createRequestLog][requestId({}) bizId({}) 记录请求日志失败]", requestLog.getRequestId(), requestLog.getBizId(), ex);
        }
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS), DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.AGENT_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 限制调用次数的工具：节点结束（含超时、运行停止）后不再执行；超出总次数时不执行原工具，提示模型直接回答
     *
     * 模型可以改正的错误（{@link AiToolExecutionException}）作为工具结果返回给模型；其它异常记到
     * {@link AiToolContext#getFatalError()}，由 {@link AiSessionAgentMiddleware} 在这批工具之后结束 HarnessAgent，节点失败
     */
    static class LimitedToolCallback implements AgentTool {

        private final AgentTool delegate;
        private final AiToolContext toolContext;
        /**
         * 本次执行的工具调用总次数，各工具共用
         */
        private final AtomicInteger callCount;
        private final int maxCalls;
        /**
         * 节点是否已结束
         */
        private final AtomicBoolean stopped;

        LimitedToolCallback(AgentTool delegate, AiToolContext toolContext, AtomicInteger callCount, int maxCalls,
                            AtomicBoolean stopped) {
            this.delegate = delegate;
            this.toolContext = toolContext;
            this.callCount = callCount;
            this.maxCalls = maxCalls;
            this.stopped = stopped;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public String getDescription() {
            return delegate.getDescription();
        }

        @Override
        public Map<String, Object> getParameters() {
            return delegate.getParameters();
        }

        @Override
        public String getTitle() {
            return delegate.getTitle();
        }

        @Override
        public boolean isTimeoutManaged() {
            // 由节点的超时控制，不使用 AgentScope 默认的工具超时
            return true;
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.defer(() -> {
                if (stopped.get()) {
                    return Mono.error(new CancellationException("节点已超时或运行已停止"));
                }
                // 同批前面的工具已出现故障：节点即将失败，不再执行
                if (toolContext.getFatalError().get() != null) {
                    return Mono.error(new CancellationException("节点执行失败"));
                }
                if (callCount.incrementAndGet() > maxCalls) {
                    return Mono.just(ToolResultBlock.text(
                            StrUtil.format("本次的工具调用次数已达上限（{} 次），请基于已有信息直接回答", maxCalls)));
                }
                return delegate.callAsync(param).onErrorResume(error -> {
                    if (error instanceof AiToolExecutionException) {
                        return Mono.just(ToolResultBlock.text(
                                AiCommonUtils.getErrorMessage(error)));
                    }
                    toolContext.getFatalError().compareAndSet(null, error);
                    return Mono.error(error);
                });
            });
        }

    }

    /**
     * 限制调用次数的原生工具：与 {@link LimitedToolCallback} 共用总次数与停止判断，执行前由拦截器调用
     */
    static class LimitedNativeTool implements AiHarnessNativeTool {

        private final AiHarnessNativeTool delegate;
        private final AtomicInteger callCount;
        private final int maxCalls;
        private final AtomicBoolean stopped;

        // TODO @AI：lombok 简化；
        LimitedNativeTool(AiHarnessNativeTool delegate, AtomicInteger callCount, int maxCalls, AtomicBoolean stopped) {
            this.delegate = delegate;
            this.callCount = callCount;
            this.maxCalls = maxCalls;
            this.stopped = stopped;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public String getDisplayName() {
            return delegate.getDisplayName();
        }

        @Override
        public String getTitle() {
            return delegate.getTitle();
        }

        @Override
        public void beforeCall(Map<String, Object> input, AiToolContext context) {
            if (stopped.get()) {
                throw new CancellationException("节点已超时或运行已停止");
            }
            if (context.getFatalError().get() != null) {
                throw new CancellationException("节点执行失败");
            }
            if (callCount.incrementAndGet() > maxCalls) {
                throw new AiToolExecutionException(
                        StrUtil.format("本次的工具调用次数已达上限（{} 次），请基于已有信息直接回答", maxCalls));
            }
            delegate.beforeCall(input, context);
        }

    }

}
