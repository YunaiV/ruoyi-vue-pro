package cn.iocoder.yudao.module.ai.tool.subagent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamRuntime;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai.util.AiSubAgentUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;

/**
 * 子 Agent 的工具提供者：提供唯一的 call_agent，把子任务委派给 Agent 配置的子 Agent
 *
 * 1. 候选按当前层的 Agent 配置与会话用户动态枚举：启用、对会话用户可用、不是自己；不为每个子 Agent 注册一个工具
 * 2. 每次调用创建一个只读子会话，按父链三字段（父会话、父消息、父 tool call）关联；嵌套深度达到上限的一层不再提供
 * 3. 同步执行：子 Agent 的结果就是原 tool call 的唯一结果，超出上限截断，完整结果保留在子会话；上层停止时随之停止
 * 4. 后台执行：立即返回启动回执，结束后以通知回到上层，不改写原工具结果
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSubAgentToolProvider implements AiToolProvider {

    /**
     * 工具名
     */
    public static final String NAME = "call_agent";
    /**
     * 工具标题
     */
    public static final String TITLE = "子 Agent";

    /**
     * 入参：任务的简短描述
     */
    static final String PARAM_DESCRIPTION = "description";
    /**
     * 入参：交给子 Agent 的任务内容
     */
    static final String PARAM_PROMPT = "prompt";
    /**
     * 入参：子 Agent 类型
     */
    static final String PARAM_SUBAGENT_TYPE = "subagent_type";
    /**
     * 入参：是否在后台执行
     */
    static final String PARAM_RUN_IN_BACKGROUND = "run_in_background";

    /**
     * 工具描述
     */
    private static final String DESCRIPTION = "把一个独立的子任务委派给子 Agent 执行。子 Agent 在独立的会话中工作，看不到当前对话，只能看到 prompt；执行结束后返回它的最终回复。\n"
            + "使用说明：\n"
            + "- subagent_type 必须是下列子 Agent 之一；prompt 写清完整任务、必要背景与期望返回的内容\n"
            + "- description 用 3~10 个字概括任务，用于展示\n"
            + "- run_in_background 为 true 时后台执行：立即返回启动回执，子 Agent 结束后会以系统通知告知结果，不要轮询或重复调用；需要依赖结果才能继续时，用同步执行\n"
            + "- 子 Agent 返回的内容用户看不到，需要时请在回复中转述\n"
            + "可用的子 Agent：";

    /**
     * 后台启动成功的回执；参数依次为子 Agent 名称、子会话编号
     */
    private static final String BACKGROUND_RECEIPT = "已在后台启动子 Agent「{}」（子会话 {}）。结束后会以系统通知告知结果，无需轮询或重复调用，可以继续处理其他事情。";
    /**
     * 后台启动状态无法确认时的回执；参数依次为子 Agent 名称、子会话编号
     */
    private static final String BACKGROUND_LAUNCH_UNKNOWN = "后台子 Agent「{}」（子会话 {}）的启动状态暂无法确认：它可能已在后台执行，"
            + "请不要重复委派同一任务；后续状态可在该工具卡中查看。";
    /**
     * 当前 Agent 也是子 Agent 时，后台回执追加的提醒
     */
    private static final String BACKGROUND_RECEIPT_CHILD_NOTE = "注意：你自己也是子 Agent，本次回复结束之后才完成的后台结果不会再送达；需要依赖结果时请改用同步执行。";

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private AiAgentService agentService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionService sessionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiSessionStreamRuntime sessionStreamRuntime;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 未开启、未选择、已达最大嵌套深度时不提供
        AiAgentDO agent = context.getAgent();
        if (!agent.getSubAgentEnabled() || CollUtil.isEmpty(agent.getSubAgentIds())
                || context.getDepth() >= aiProperties.getSession().getSubAgent().getMaxDepth()) {
            return Collections.emptyList();
        }
        // 2. 候选：按配置顺序，只保留启用、对会话用户可用的 Agent；可以是自己，嵌套由上面的最大深度限制
        Map<String, AiAgentDO> candidates = buildCandidates(agent, context.getUserId());
        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }
        // 3. 定义：候选列在描述末尾，subagent_type 限定为候选
        ToolDefinition definition = ToolDefinition.builder().name(NAME).description(buildDescription(candidates))
                .inputSchema(buildInputSchema(candidates.keySet())).build();
        context.getToolTitles().put(NAME, TITLE);
        return Collections.singletonList(new SubAgentToolCallback(definition, context, candidates));
    }

    /**
     * 构建候选：键为 Agent 名称，同名时追加「#编号」区分
     */
    private Map<String, AiAgentDO> buildCandidates(AiAgentDO agent, Long userId) {
        // 1. 按配置顺序（去重）取开启、对用户可见的子 Agent
        Map<Long, AiAgentDO> agentMap = agentService.getAgentMap(agent.getSubAgentIds());
        List<AiAgentDO> agents = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(agent.getSubAgentIds())) {
            AiAgentDO item = agentMap.get(id);
            if (item != null && CommonStatusEnum.isEnable(item.getStatus()) && agentService.isAgentVisible(item, userId)) {
                agents.add(item);
            }
        }
        // 2. 同名时追加「#编号」区分，键即 subagent_type 的可选值
        Map<String, Long> nameCounts = new HashMap<>();
        agents.forEach(item -> nameCounts.merge(item.getName(), 1L, Long::sum));
        Map<String, AiAgentDO> candidates = new LinkedHashMap<>();
        agents.forEach(item -> candidates.put(nameCounts.get(item.getName()) > 1
                ? item.getName() + "#" + item.getId() : item.getName(), item));
        return candidates;
    }

    /**
     * 构建工具描述：固定说明 + 每个候选的键与描述
     */
    private static String buildDescription(Map<String, AiAgentDO> candidates) {
        StringBuilder description = new StringBuilder(DESCRIPTION);
        candidates.forEach((key, agent) -> {
            description.append("\n- ").append(key);
            if (StrUtil.isNotBlank(agent.getDescription())) {
                description.append("：").append(StrUtil.cleanBlank(agent.getDescription()));
            }
        });
        return description.toString();
    }

    /**
     * 构建入参的 JSON Schema：description、prompt、subagent_type（限定为候选的键）、run_in_background
     */
    static String buildInputSchema(Collection<String> keys) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(PARAM_DESCRIPTION, ImmutableMap.of("type", "string", "description", "任务的简短描述（3~10 个字），用于展示"));
        properties.put(PARAM_PROMPT, ImmutableMap.of("type", "string", "description", "交给子 Agent 的完整任务"));
        properties.put(PARAM_SUBAGENT_TYPE, ImmutableMap.of("type", "string", "enum", new ArrayList<>(keys),
                "description", "执行任务的子 Agent"));
        properties.put(PARAM_RUN_IN_BACKGROUND, ImmutableMap.of("type", "boolean", "description", "是否后台执行，默认 false"));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", ImmutableList.of(PARAM_DESCRIPTION, PARAM_PROMPT, PARAM_SUBAGENT_TYPE));
        schema.put("additionalProperties", false);
        return JsonUtils.toJsonString(schema);
    }

    /**
     * call_agent 工具回调
     */
    @RequiredArgsConstructor
    private class SubAgentToolCallback implements ToolCallback {

        /**
         * 对模型暴露的定义
         */
        private final ToolDefinition definition;
        /**
         * 本轮的工具上下文
         */
        private final AiToolContext context;
        /**
         * 候选：键 → Agent
         */
        private final Map<String, AiAgentDO> candidates;

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            // 1. 解析并校验入参：不通过时由工具循环把错误返回给模型
            JsonNode input = JsonUtils.parseTreeQuietly(toolInput);
            String description = StrUtil.trim(JsonUtils.getText(input, PARAM_DESCRIPTION));
            String prompt = StrUtil.trim(JsonUtils.getText(input, PARAM_PROMPT));
            String key = StrUtil.trim(JsonUtils.getText(input, PARAM_SUBAGENT_TYPE));
            boolean background = input != null && input.path(PARAM_RUN_IN_BACKGROUND).asBoolean(false);
            if (StrUtil.isBlank(description) || StrUtil.isBlank(prompt)) {
                throw fail("description、prompt 不能为空");
            }
            AiAgentDO candidate = candidates.get(key);
            if (candidate == null) {
                throw fail("subagent_type 必须是以下之一：" + String.join("、", candidates.keySet()));
            }
            String toolCallId = claimToolCallId(toolInput);
            // 2. 工具线程没有租户上下文：按本轮的租户执行
            return TenantUtils.execute(context.getTenantId(), () -> callAgent(candidate, toolCallId, description, prompt, background));
        }

        /**
         * 后台投递失败的补偿：只有确认尚未被 worker 接管时，才把占位标记为失败
         *
         * 补偿本身也失败时，无法确认是否已入队：保留占位，返回「启动状态暂无法确认」的错误，不给出启动回执。
         * 已入队的由 worker 正常收尾；实际未投递的，读取工具卡、续传子会话时按已有的超时、丢失判定收尾，结果按通知回到上层
         *
         * @return 是否已标记为失败；false 表示已被接管或已有终态
         */
        private boolean failLaunch(AiAgentDO agent, AiSessionMessageDO message) {
            try {
                return sessionStreamRuntime.failUnclaimedMessage(message.getId());
            } catch (Exception e) {
                log.error("[failLaunch][子会话消息({}) 投递失败的补偿失败]", message.getId(), e);
                throw fail(StrUtil.format(BACKGROUND_LAUNCH_UNKNOWN, agent.getName(), message.getSessionId()));
            }
        }

        /**
         * 调用子 Agent：复核可用 → 创建子会话并登记到本次 tool 分块 → 后台执行时投递任务、返回启动回执；
         * 同步执行时在当前工具线程执行，返回子会话的结果
         */
        private String callAgent(AiAgentDO candidate, String toolCallId, String description, String prompt, boolean background) {
            // 1.1 调用时按会话用户复核子 Agent 仍可用
            AiAgentDO agent;
            try {
                agent = agentService.validateAgentUsable(candidate.getId(), context.getUserId());
            } catch (Exception e) {
                throw fail(StrUtil.format("子 Agent「{}」当前不可用", candidate.getName()));
            }
            // 1.2 创建子会话，并写到本次 tool 分块，供下钻、停止
            AiSessionMessageDO message = sessionService.createSubAgentSession(context, toolCallId, agent,
                    description, prompt, background);
            if (context.getPartUpdater() != null) {
                context.getPartUpdater().updateSubAgent(context.getCurrentPartId().get(), new AiSessionMessageDO.SubAgent()
                        .setSessionId(message.getSessionId()).setMessageId(message.getId())
                        .setAgentId(agent.getId()).setAgentName(agent.getName()).setBackground(background));
            }

            // 2. 后台执行：投递任务，返回启动回执；结果按通知回到上层
            if (background) {
                try {
                    sessionStreamRuntime.submit(message.getId(), agent.getId(), message.getSessionId(), prompt, null);
                } catch (Exception e) {
                    // 投递失败（含超时等结果不确定）：只有确认尚未被 worker 接管时，占位才标记为失败并返回错误；
                    // 已接管、已结束时保留同一占位与真实结果，照常返回启动回执；无法确认时返回明确的状态
                    log.warn("[callAgent][助手消息({}) 子会话({}) 后台投递失败]", context.getMessageId(), message.getSessionId(), e);
                    if (failLaunch(agent, message)) {
                        throw fail("后台启动子 Agent 失败，请稍后重试");
                    }
                }
                String receipt = StrUtil.format(BACKGROUND_RECEIPT, agent.getName(), message.getSessionId());
                return context.getDepth() > 0 ? receipt + "\n" + BACKGROUND_RECEIPT_CHILD_NOTE : receipt;
            }

            // 3. 同步执行：在当前工具线程执行，结果即原 tool call 的结果
            AiSessionMessageDO result = sessionStreamRuntime.runSubAgent(context, message.getId(), agent.getId(),
                    message.getSessionId(), prompt);
            Integer status = result != null ? result.getStatus() : null;
            int maxLength = aiProperties.getSession().getSubAgent().getResultMaxLength();
            if (AiSessionMessageStatusEnum.isSuccess(status)) {
                return AiSubAgentUtils.buildResultText(result, maxLength);
            }
            // 3.1 已停止：上层停止时随之停止，本轮按停止收尾
            if (AiSessionMessageStatusEnum.STOPPED.getStatus().equals(status)) {
                throw new CancellationException("子 Agent 已停止");
            }
            // 3.2 失败：已生成的部分随错误一起返回给模型
            String partial = result != null ? AiSessionUtils.getText(result.getParts()) : null;
            throw fail(StrUtil.isBlank(partial) ? "子 Agent 执行失败"
                    : "子 Agent 执行失败，已生成的部分：\n" + AiSessionUtils.truncate(partial, maxLength));
        }

        /**
         * 认领本次调用的原始 tool call id：同一批多次调用时，优先按入参匹配，其次按顺序，不重复认领
         */
        private String claimToolCallId(String toolInput) {
            List<AssistantMessage.ToolCall> toolCalls = context.getCurrentToolCalls().get().stream()
                    .filter(toolCall -> NAME.equals(toolCall.name()) && StrUtil.isNotBlank(toolCall.id())
                            && !context.getClaimedToolCallIds().contains(toolCall.id())).collect(Collectors.toList());
            AssistantMessage.ToolCall matched = CollUtil.findOne(toolCalls, toolCall -> ObjUtil.equal(toolCall.arguments(), toolInput));
            for (AssistantMessage.ToolCall toolCall : matched != null ? ImmutableList.of(matched) : toolCalls) {
                if (context.getClaimedToolCallIds().add(toolCall.id())) {
                    return toolCall.id();
                }
            }
            return null;
        }

        /**
         * 构建 call_agent 的工具执行异常，携带错误说明
         */
        private ToolExecutionException fail(String message) {
            return new ToolExecutionException(definition, new IllegalArgumentException(message));
        }

    }

}
