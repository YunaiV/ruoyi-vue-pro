package cn.iocoder.yudao.module.ai.tool;

import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolUseBlock;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * AI 工具上下文：一次回复内所有工具共享
 *
 * 工具在模型线程中执行，没有租户与登录上下文，所需信息都从这里获取
 *
 * @author 芋道源码
 */
@Getter
@Builder
public class AiToolContext {

    /**
     * 租户编号
     */
    private final Long tenantId;
    /**
     * 会话用户编号
     */
    private final Long userId;
    /**
     * Agent
     */
    private final AiAgentDO agent;
    /**
     * 会话编号
     */
    private final Long sessionId;
    /**
     * 助手消息编号
     */
    private final Long messageId;
    /**
     * 本轮是否提供联网搜索：由输入框的联网按钮决定，默认关闭
     */
    private final boolean webSearch;
    /**
     * 引用登记：knowledge_search、web_search、web_fetch 通过它登记结构化来源
     */
    private final RefCollector refCollector;
    /**
     * 分块更新：call_agent 创建子会话后，把子会话写到执行中的 tool 分块，供下钻与停止
     */
    private final PartUpdater partUpdater;
    /**
     * 是否可以请求用户确认工具调用：用户会话为 true；没有用户可以确认的场景（子 Agent、工作流的 Agent 节点）为 false，
     * 这时需要确认的工具不执行，见 {@link AiToolConfirmGate}
     */
    private final boolean toolConfirmEnabled;

    /**
     * 子 Agent 嵌套深度：用户会话为 0，子会话逐层加 1
     */
    private final int depth;
    /**
     * 根会话编号：用户会话为自身；子会话为最上层的用户会话，用于用量按根会话计数
     */
    private final Long rootSessionId;
    /**
     * 后台子 Agent 的通知来源：每批工具执行之后读取，为空时不读取
     */
    private final NoticeSource noticeSource;
    /**
     * 本次执行的沙箱：Agent 绑定沙箱配置、且执行前已确保容器就绪时有值；未绑定或本次不可用时为空
     */
    private final AiSandboxRuntimeBO sandbox;
    /**
     * 本条回复的 Hook 链：Agent 没有选用 Hook 时是空链
     */
    @Builder.Default
    private final AiAgentHookChain hookChain = AiAgentHookChain.EMPTY;
    /**
     * 最大迭代轮数：一条回复里工具循环的轮数上限，一轮是模型的一次工具调用请求及其执行；0 表示不限制
     */
    private final int maxIterations;
    /**
     * 已开始的工具循环轮数：每批工具执行之前加一
     */
    @Builder.Default
    private final AtomicInteger iteration = new AtomicInteger();
    /**
     * 工具调用预算是否已用完：为空时不判断。工作流的 Agent 节点按工具调用总次数上限传入，
     * 用完后「必须使用 / 指定工具」的下一次模型请求改为「不使用」，见 {@link #getToolChoiceStrategy()}
     */
    private final BooleanSupplier toolBudgetExhausted;

    /**
     * 按工具名统计的调用次数，用于单个工具的每条回复上限
     */
    @Builder.Default
    private final Map<String, AtomicInteger> callCounts = new ConcurrentHashMap<>();
    /**
     * 工具名 → 展示标题，由各工具提供者登记；未登记时前端显示工具名
     */
    @Builder.Default
    private final Map<String, String> toolTitles = new ConcurrentHashMap<>();
    /**
     * 调用前需要用户确认的工具名，由各工具提供者登记；未登记的工具直接执行
     */
    @Builder.Default
    private final Set<String> confirmToolNames = ConcurrentHashMap.newKeySet();
    /**
     * 延迟加载的工具名，由各工具提供者登记：不直接发给模型，经 HarnessAgent 原生 tool_search 检索到之后才可见
     */
    @Builder.Default
    private final Set<String> deferredToolNames = ConcurrentHashMap.newKeySet();

    /**
     * 当前这批工具调用：模型响应中的原始调用（编号、名称、入参），在执行这批工具之前由
     * {@link cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionAgentMiddleware} 记录。ask_question、call_agent 据此取得原始调用、判断是否单独调用
     */
    @Builder.Default
    private final AtomicReference<List<ToolUseBlock>> currentToolCalls = new AtomicReference<>(Collections.emptyList());
    /**
     * 本次回复是否走 OpenAI Responses 路由（官方端点、Azure v1）：会话运行时按本次的模型写入
     */
    @Builder.Default
    private final AtomicBoolean responsesRoute = new AtomicBoolean();
    /**
     * 本次回复中已执行完的工具批次（正文、工具调用、工具结果与通知位置），按原顺序：只在 {@link #responsesRoute} 时由
     * {@link cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionAgentMiddleware} 在每次模型请求之前更新；
     * ask_question、工具调用确认连同它们一起保存，续接时按原顺序回放，见 AiAskQuestionUtils#buildResponsesItems
     */
    @Builder.Default
    private final AtomicReference<List<AiSessionMessageDO.ResponsesItem>> completedResponsesItems =
            new AtomicReference<>(Collections.emptyList());
    /**
     * 工具执行中出现的、需要让整条回复失败的异常：由 {@link AiToolCallbackRecorder} 记录，
     * {@link cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionAgentMiddleware} 据此在这批工具之后结束 Agent，运行时再抛出，与工具异常直接终止回复的既有行为一致
     */
    @Builder.Default
    private final AtomicReference<Throwable> fatalError = new AtomicReference<>();
    /**
     * 工具交给记录器的结构化数据（提问、任务清单）：工具在执行线程内写入，
     * {@link AiToolCallbackRecorder} 登记成功时随分块一起保存，执行结束后清除
     */
    @Builder.Default
    private final ThreadLocal<AiSessionMessageDO.ToolCall> toolCallData = new ThreadLocal<>();
    /**
     * 本轮是否已登记待回答的提问、待确认的工具调用：会话运行时的工具循环据此在下一次模型请求之前结束本轮
     */
    @Builder.Default
    private final AtomicBoolean askPending = new AtomicBoolean();
    /**
     * 续接时用户已允许的工具名：续接任务执行这次调用之前写入，{@link AiToolConfirmGate} 取出后不再确认，只生效一次
     */
    @Builder.Default
    private final AtomicReference<String> approvedToolName = new AtomicReference<>();
    /**
     * 续接时用户已允许的这次调用登记「待确认」的时间，毫秒时间戳：与 {@link #approvedToolName} 一起写入，执行结束后清除。
     * 工具的执行目标在这之后有变化时（例如 Agent 换绑同名 MCP、MCP 改了连接），用户允许的已不是同一个目标，不执行
     */
    @Builder.Default
    private final AtomicReference<Long> approvedConfirmTime = new AtomicReference<>();
    /**
     * 当前执行中的 tool 分块编号：由 {@link AiToolCallbackRecorder} 在执行线程内写入，执行结束后清除
     */
    @Builder.Default
    private final ThreadLocal<String> currentPartId = new ThreadLocal<>();
    /**
     * 已被 call_agent 认领的原始调用编号：同一批多次调用时，按名称、入参依次认领，不重复使用
     */
    @Builder.Default
    private final Set<String> claimedToolCallIds = ConcurrentHashMap.newKeySet();
    /**
     * 正在执行工具的线程：AgentScope 在 Reactor 线程上执行工具，回复停止时只中断 worker 线程到不了这里，
     * 由会话运行时在停止时调用 {@link ToolThreads#interrupt()} 一并中断，等待中的工具（如工作流）据此停止
     */
    @Builder.Default
    private final ToolThreads toolThreads = new ToolThreads();

    /**
     * 当前这批工具是否已超出最大迭代轮数：超出后工具不再执行，由模型基于已有结果收尾
     *
     * @return 是否超出
     */
    public boolean isIterationExceeded() {
        return maxIterations > 0 && iteration.get() > maxIterations;
    }

    /**
     * 下一次模型请求生效的工具选择策略：一般是 Agent 的配置；
     * 配置为「必须使用 / 指定工具」且已达最大迭代轮数、或工具调用预算已用完时改为「不使用」，让模型基于已有结果收尾，避免无法结束
     *
     * @return 工具选择策略，可为空（按自动）
     */
    public Integer getToolChoiceStrategy() {
        Integer strategy = agent != null ? agent.getToolChoiceStrategy() : null;
        boolean forced = AiToolChoiceStrategyEnum.isRequired(strategy) || AiToolChoiceStrategyEnum.isSpecific(strategy);
        if (!forced) {
            return strategy;
        }
        boolean iterationReached = maxIterations > 0 && iteration.get() >= maxIterations;
        boolean budgetExhausted = toolBudgetExhausted != null && toolBudgetExhausted.getAsBoolean();
        if (iterationReached || budgetExhausted) {
            return AiToolChoiceStrategyEnum.NONE.getStrategy();
        }
        return strategy;
    }

    /**
     * 工具选择策略为「指定工具」时的工具名称
     *
     * @return 工具名称，可为空
     */
    public String getToolChoiceName() {
        return agent != null ? agent.getToolChoiceName() : null;
    }

    /**
     * 递增并返回指定工具在本条回复中的调用次数
     *
     * @param toolName 工具名
     * @return 包含本次在内的调用次数
     */
    public int incrementCallCount(String toolName) {
        return callCounts.computeIfAbsent(toolName, key -> new AtomicInteger()).incrementAndGet();
    }

    /**
     * 取出并清除工具交给记录器的结构化数据
     *
     * @return 结构化数据；没有时为 null
     */
    public AiSessionMessageDO.ToolCall takeToolCallData() {
        AiSessionMessageDO.ToolCall data = toolCallData.get();
        toolCallData.remove();
        return data;
    }

    /**
     * 本轮是否已登记待回答的提问
     *
     * @return 是否待回答
     */
    public boolean isAskPending() {
        return askPending.get();
    }

    /**
     * 取出续接时用户已允许的工具名：与指定工具名一致时清除并返回 true；按内容比较，工具名可能来自不同的字符串实例
     *
     * @param toolName 工具名
     * @return 是否为用户已允许的这次调用
     */
    public boolean takeApprovedToolName(String toolName) {
        return toolName != null && toolName.equals(
                approvedToolName.getAndUpdate(value -> toolName.equals(value) ? null : value));
    }

    /**
     * 引用登记：按分块编号、网页 URL 去重，顺序按首次登记
     */
    public interface RefCollector {

        /**
         * 登记知识库分块
         *
         * @param chunks 分块
         */
        void addChunks(List<ChunkRef> chunks);

        /**
         * 登记联网来源
         *
         * @param pages 网页
         */
        void addWebPages(List<AiWebSearchResponse.WebPage> pages);

    }

    /**
     * 分块更新：更新执行中 tool 分块的结构化数据并下发
     */
    public interface PartUpdater {

        /**
         * 登记 call_agent 创建的子会话
         *
         * @param partId   分块编号
         * @param subAgent 子会话
         */
        void updateSubAgent(String partId, AiSessionMessageDO.SubAgent subAgent);

    }

    /**
     * 后台子 Agent 的通知来源
     */
    public interface NoticeSource {

        /**
         * 读取已结束、尚未通知的后台子 Agent 结果：读取后即标记为已通知，并登记为 notice 分块
         *
         * @return 发给模型的通知消息；没有时返回 null
         */
        Msg poll();

    }

    /**
     * 正在执行工具的线程登记：停止与登记、注销互斥，停止之后不再登记新线程
     *
     * 只清除由这里设置的中断标志：工具线程是 Reactor 的池化线程，注销时不清除会把中断带到下一个任务；
     * 停止前已被中断的线程（如在 worker 线程直接执行的续接工具）不在此处清除
     */
    public static class ToolThreads {

        /**
         * 正在执行工具的线程
         */
        private final Set<Thread> threads = new HashSet<>();
        /**
         * 由 {@link #interrupt()} 设置了中断标志的线程
         */
        private final Set<Thread> interrupted = new HashSet<>();
        /**
         * 是否已停止
         */
        private boolean stopped;

        /**
         * 登记当前线程开始执行工具
         *
         * @throws CancellationException 已停止
         */
        public synchronized void enter() {
            if (stopped) {
                throw new CancellationException("生成已停止");
            }
            threads.add(Thread.currentThread());
        }

        /**
         * 注销当前线程，并清除停止时由这里设置的中断标志
         */
        public synchronized void exit() {
            Thread thread = Thread.currentThread();
            threads.remove(thread);
            if (interrupted.remove(thread)) {
                Thread.interrupted();
            }
        }

        /**
         * 停止：中断正在执行工具的线程；之后不再登记新线程
         */
        public synchronized void interrupt() {
            stopped = true;
            for (Thread thread : threads) {
                if (!thread.isInterrupted()) {
                    interrupted.add(thread);
                    thread.interrupt();
                }
            }
        }

    }

    /**
     * 知识库分块引用
     *
     * @param id           分块编号
     * @param knowledgeId  知识库编号
     * @param documentId   文档编号
     * @param documentName 文档名称
     * @param content      分块内容
     * @param score        相似度
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChunkRef {

        private Long id;
        private Long knowledgeId;
        private Long documentId;
        private String documentName;
        private String content;
        private Double score;

    }

}
