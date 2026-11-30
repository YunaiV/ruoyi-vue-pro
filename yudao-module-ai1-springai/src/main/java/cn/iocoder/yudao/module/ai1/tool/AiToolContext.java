package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import lombok.Builder;
import lombok.Getter;
import org.springframework.ai.chat.messages.AssistantMessage;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

// TODO @AI：jdk8 兼容性；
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
     * 当前这批工具调用：模型响应中的原始调用（编号、名称、入参），在执行这批工具之前由
     * {@link AiToolCallCaptureManager} 记录。工具回调拿不到调用编号，ask_question 据此取得原始调用、判断是否单独调用
     */
    @Builder.Default
    private final AtomicReference<List<AssistantMessage.ToolCall>> currentToolCalls = new AtomicReference<>(Collections.emptyList());
    /**
     * 工具交给记录器的结构化数据（提问、计划清单）：工具在执行线程内写入，
     * {@link AiToolCallbackRecorder} 登记成功时随分块一起保存，执行结束后清除
     */
    @Builder.Default
    private final ThreadLocal<AiSessionMessageDO.ToolCall> toolCallData = new ThreadLocal<>();
    /**
     * 本轮是否已登记待回答的提问：InterruptAdvisor 据此在下一次模型请求之前结束本轮
     */
    @Builder.Default
    private final AtomicBoolean askPending = new AtomicBoolean();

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
     * 知识库分块引用
     *
     * @param id           分块编号
     * @param knowledgeId  知识库编号
     * @param documentId   文档编号
     * @param documentName 文档名称
     * @param content      分块内容
     * @param score        相似度
     */
    public record ChunkRef(Long id, Long knowledgeId, Long documentId, String documentName,
                            String content, Double score) {
    }

    /**
     * 工具上下文 Map 的键，便于工具从 {@link org.springframework.ai.chat.model.ToolContext} 取回上下文
     */
    public static final String TOOL_CONTEXT_KEY = "AI_TOOL_CONTEXT";

}
