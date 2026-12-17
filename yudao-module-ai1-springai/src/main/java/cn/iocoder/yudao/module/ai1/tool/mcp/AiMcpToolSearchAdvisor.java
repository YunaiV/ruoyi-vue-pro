package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.tool.AiToolCallCaptureManager;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionEligibilityChecker;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.tool.resolution.StaticToolCallbackResolver;
import org.springframework.ai.tool.toolsearch.ToolIndex;
import org.springframework.ai.tool.toolsearch.ToolSearchTool;
import org.springframework.ai.tool.toolsearch.eviction.NeverEvictStrategy;
import org.springframework.ai.tool.toolsearch.index.regex.RegexToolIndex;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * MCP 工具的按需检索：基于 Spring AI 官方的 {@link ToolSearchToolCallingAdvisor}，只延迟加载 MCP 中不需要用户确认的工具
 *
 * 1. 它本身就是工具循环，取代默认的 ToolCallingAdvisor，同一次调用只挂一个，工具不会被执行两次；
 *    执行仍交给传入的 ToolCallingManager（会话里是 AiToolCallCaptureManager），提问续接、确认门控不变。
 *    会话与工作流都经 {@link #buildToolCallingAdvisor} 在它与普通的 ToolCallingAdvisor 之间选择
 * 2. 只为延迟工具建索引；其余工具（平台工具、需要确认的 MCP 工具）每轮都随请求发送，顺序与装配时一致，
 *    检索工具 toolSearchTool 排在第一个延迟工具的位置，检索到的工具按装配顺序加入
 * 3. 检索工具经调用方的包装执行（会话里是 AiToolCallbackRecorder，工作流里是次数限制）：与其它工具一样登记分块、
 *    计入次数上限、经过 Hook、停止后不执行
 * 4. 检索结果不是工具名数组时（超出上限的提示、被 Hook 改写、执行失败的说明）不参与选取，避免原生解析异常中断本轮
 * 5. 模型未经检索直接调用延迟工具时，由 {@link #buildToolCallingManager} 的解析器找到同一个包装后的工具执行，
 *    与原先经代理工具按名称调用一致；授权仍由工具自身在每次调用时复查
 * 6. 每次调用新建：索引按实例自己的编号建立，随实例回收，不跨回复缓存
 *
 * @author 芋道源码
 */
public class AiMcpToolSearchAdvisor extends ToolSearchToolCallingAdvisor {

    /**
     * 检索工具名：官方 {@link ToolSearchTool} 固定的名称
     */
    public static final String TOOL_SEARCH_NAME = "toolSearchTool";
    /**
     * 检索工具单次返回的最大条数：模型没有指定时使用
     */
    private static final int TOOL_SEARCH_LIMIT = 8;
    /**
     * 请求上下文中索引编号的键
     */
    private static final String INDEX_ID_KEY = AiMcpToolSearchAdvisor.class.getName() + ".indexId";
    /**
     * 请求上下文中本次调用全部工具（按装配顺序）的键：同步循环会把上一轮选取后的工具带到下一轮，选取时以它为准
     */
    private static final String TOOL_CALLBACKS_KEY = AiMcpToolSearchAdvisor.class.getName() + ".toolCallbacks";
    /**
     * 检索工具的定义：随请求发送，调用方据此估算本轮固定占用的输入
     */
    public static final ToolDefinition TOOL_SEARCH_DEFINITION = buildToolSearchCallback(null).getToolDefinition();

    /**
     * 延迟加载的工具名
     */
    private final Set<String> deferredToolNames;
    /**
     * 包装后的检索工具
     */
    private final ToolCallback toolSearchCallback;
    /**
     * 本实例的索引编号
     */
    private final String indexId = IdUtil.fastSimpleUUID();

    public AiMcpToolSearchAdvisor(ToolCallingManager toolCallingManager, ToolExecutionEligibilityChecker eligibilityChecker,
                                  Collection<String> deferredToolNames, UnaryOperator<ToolCallback> toolSearchWrapper) {
        this(toolCallingManager, eligibilityChecker, deferredToolNames, toolSearchWrapper, new RegexToolIndex());
    }

    private AiMcpToolSearchAdvisor(ToolCallingManager toolCallingManager, ToolExecutionEligibilityChecker eligibilityChecker,
                                   Collection<String> deferredToolNames, UnaryOperator<ToolCallback> toolSearchWrapper,
                                   ToolIndex toolIndex) {
        // 系统指令由 AiMcpToolProvider 追加（计入固定占用、经 Hook），这里不再追加
        super(toolCallingManager, DEFAULT_ORDER, eligibilityChecker != null ? eligibilityChecker : DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER,
                toolIndex, "", true, TOOL_SEARCH_LIMIT, true, INDEX_ID_KEY, NeverEvictStrategy.INSTANCE);
        this.deferredToolNames = new HashSet<>(deferredToolNames);
        this.toolSearchCallback = toolSearchWrapper.apply(buildToolSearchCallback(toolIndex));
    }

    /**
     * 构建官方的检索工具：与父类内部的实例使用同一个索引
     */
    private static ToolCallback buildToolSearchCallback(ToolIndex toolIndex) {
        return MethodToolCallbackProvider.builder().toolObjects(new ToolSearchTool(toolIndex, TOOL_SEARCH_LIMIT)).build()
                .getToolCallbacks()[0];
    }

    /**
     * 构建一次调用唯一的工具循环：没有延迟加载的工具时是普通的 ToolCallingAdvisor，有时是本类；二者只挂一个，工具不会执行两次。
     * 会话与工作流共用这里的选择，各自的差异（记录原始调用、确认、次数与轮数上限）经参数传入
     *
     * @param toolCallingManager 执行工具的 manager：由 {@link #buildToolCallingManager} 构建，调用方可再包装
     * @param eligibilityChecker 本轮是否执行工具；为 null 时与默认一致（有工具调用就执行）
     * @param deferredToolNames  延迟加载的工具名；为空时用普通的 ToolCallingAdvisor
     * @param toolSearchWrapper  检索工具的包装，与其它工具一致；没有延迟加载的工具时不使用
     * @return 工具循环；每次调用新建，不能在各次调用之间共用
     */
    public static ToolCallingAdvisor buildToolCallingAdvisor(ToolCallingManager toolCallingManager,
                                                             ToolExecutionEligibilityChecker eligibilityChecker,
                                                             Collection<String> deferredToolNames,
                                                             UnaryOperator<ToolCallback> toolSearchWrapper) {
        if (deferredToolNames.isEmpty()) {
            return ToolCallingAdvisor.builder().toolCallingManager(toolCallingManager)
                    .toolExecutionEligibilityChecker(eligibilityChecker != null ? eligibilityChecker
                            : DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER).build();
        }
        return new AiMcpToolSearchAdvisor(toolCallingManager, eligibilityChecker, deferredToolNames, toolSearchWrapper);
    }

    /**
     * 构建执行工具的 manager：没有延迟加载的工具时是默认配置；有时，请求里没有的延迟工具按名称解析到同一个包装后的工具
     *
     * @param toolCallbacks     本次调用的全部工具（已包装）
     * @param deferredToolNames 延迟加载的工具名
     * @return manager；与默认配置的区别只有解析兜底
     */
    public static ToolCallingManager buildToolCallingManager(List<ToolCallback> toolCallbacks, Collection<String> deferredToolNames) {
        if (deferredToolNames.isEmpty()) {
            return AiToolCallCaptureManager.DEFAULT_DELEGATE;
        }
        List<ToolCallback> deferredCallbacks = filterList(toolCallbacks,
                callback -> deferredToolNames.contains(callback.getToolDefinition().name()));
        return ToolCallingManager.builder().toolCallbackResolver(new StaticToolCallbackResolver(deferredCallbacks))
                .resolutionFallbackEnabled(true).build();
    }

    @Override
    @SuppressWarnings("null")
    public String getName() {
        return "AiMcpToolSearchAdvisor";
    }

    // ==================== 工具循环开始：只为延迟工具建索引 ====================

    @Override
    protected ChatClientRequest doInitializeLoop(ChatClientRequest request, CallAdvisorChain chain) {
        return restoreOptions(request, super.doInitializeLoop(buildDeferredRequest(request), chain));
    }

    @Override
    protected ChatClientRequest doInitializeLoopStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return restoreOptions(request, super.doInitializeLoopStream(buildDeferredRequest(request), chain));
    }

    /**
     * 交给父类建索引的请求：只带延迟工具，并带上本实例的索引编号、本次调用的全部工具
     */
    private ChatClientRequest buildDeferredRequest(ChatClientRequest request) {
        ToolCallingChatOptions options = getToolCallingOptions(request);
        if (options == null) {
            return request;
        }
        List<ToolCallback> toolCallbacks = new ArrayList<>(CollUtil.emptyIfNull(options.getToolCallbacks()));
        List<ToolCallback> deferredCallbacks = filterList(toolCallbacks,
                callback -> deferredToolNames.contains(callback.getToolDefinition().name()));
        ChatClientRequest deferredRequest = withOptions(request,
                ((ToolCallingChatOptions.Builder<?>) options.mutate()).toolCallbacks(deferredCallbacks).build());
        deferredRequest.context().put(INDEX_ID_KEY, indexId);
        deferredRequest.context().put(TOOL_CALLBACKS_KEY, toolCallbacks);
        return deferredRequest;
    }

    /**
     * 父类初始化后的请求换回完整的工具：父类只改了上下文（缓存的延迟工具、索引编号）
     */
    private static ChatClientRequest restoreOptions(ChatClientRequest original, ChatClientRequest initialized) {
        return initialized == original ? original : withOptions(initialized, original.prompt().getOptions());
    }

    // ==================== 每次模型请求之前：常驻工具 + 检索工具 + 检索到的工具 ====================

    @Override
    protected ChatClientRequest doBeforeCall(ChatClientRequest request, CallAdvisorChain chain) {
        return mergeSelected(request, super.doBeforeCall(buildSearchRequest(request), chain));
    }

    @Override
    protected ChatClientRequest doBeforeStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return mergeSelected(request, super.doBeforeStream(buildSearchRequest(request), chain));
    }

    /**
     * 交给父类选取工具的请求：去掉不是工具名数组的检索结果，其余消息不变
     */
    private static ChatClientRequest buildSearchRequest(ChatClientRequest request) {
        List<Message> messages = request.prompt().getInstructions();
        List<Message> sanitized = null;
        for (int i = 0; i < messages.size(); i++) {
            if (!(messages.get(i) instanceof ToolResponseMessage)) {
                continue;
            }
            ToolResponseMessage message = (ToolResponseMessage) messages.get(i);
            List<ToolResponseMessage.ToolResponse> responses = filterList(message.getResponses(),
                    response -> !TOOL_SEARCH_NAME.equalsIgnoreCase(response.name()) || isToolNameArray(response.responseData()));
            if (responses.size() == message.getResponses().size()) {
                continue;
            }
            if (sanitized == null) {
                sanitized = new ArrayList<>(messages);
            }
            sanitized.set(i, ToolResponseMessage.builder().responses(responses).metadata(message.getMetadata()).build());
        }
        if (sanitized == null) {
            return request;
        }
        return request.mutate().prompt(request.prompt().mutate().messages(sanitized).build()).build();
    }

    /**
     * 检索结果是否为工具名数组：官方检索工具成功时返回的格式
     */
    private static boolean isToolNameArray(String data) {
        JsonNode node = JsonUtils.parseTreeQuietly(data);
        if (node == null || !node.isArray()) {
            return false;
        }
        for (JsonNode item : node) {
            if (!item.isTextual()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 合并本轮发给模型的工具：按装配顺序取常驻工具与检索到的延迟工具，检索工具排在第一个延迟工具的位置；
     * 模型参数取父类改写后的（带上检索工具需要的索引编号），消息仍用原请求的
     */
    @SuppressWarnings("unchecked")
    private ChatClientRequest mergeSelected(ChatClientRequest original, ChatClientRequest selected) {
        List<ToolCallback> toolCallbacks = (List<ToolCallback>) original.context().get(TOOL_CALLBACKS_KEY);
        ToolCallingChatOptions selectedOptions = getToolCallingOptions(selected);
        if (toolCallbacks == null || selectedOptions == null) {
            return selected;
        }
        Set<String> selectedNames = new HashSet<>();
        for (ToolCallback callback : CollUtil.emptyIfNull(selectedOptions.getToolCallbacks())) {
            selectedNames.add(callback.getToolDefinition().name());
        }
        List<ToolCallback> callbacks = new ArrayList<>();
        boolean searchAdded = false;
        for (ToolCallback callback : toolCallbacks) {
            String name = callback.getToolDefinition().name();
            if (!deferredToolNames.contains(name)) {
                callbacks.add(callback);
                continue;
            }
            if (!searchAdded) {
                callbacks.add(toolSearchCallback);
                searchAdded = true;
            }
            if (selectedNames.contains(name)) {
                callbacks.add(callback);
            }
        }
        return withOptions(original, ((ToolCallingChatOptions.Builder<?>) selectedOptions.mutate()).toolCallbacks(callbacks).build());
    }

    private static ToolCallingChatOptions getToolCallingOptions(ChatClientRequest request) {
        ChatOptions options = request.prompt().getOptions();
        return options instanceof ToolCallingChatOptions ? (ToolCallingChatOptions) options : null;
    }

    private static ChatClientRequest withOptions(ChatClientRequest request, ChatOptions options) {
        return request.mutate().prompt(request.prompt().mutate().chatOptions(options).build()).build();
    }

}
