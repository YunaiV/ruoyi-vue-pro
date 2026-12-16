package cn.iocoder.yudao.module.ai1.tool.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_NAME;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_PARAMETERS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_REQUIRED;

/**
 * 工作流工具提供者：Agent 开启工作流时，把挂载的已发布工作流各自提供为一个工具
 *
 * 1. 工具名 workflow_{编号}；入参取线上版本开始节点的参数（都按字符串描述，必填的列入 required）
 * 2. 范围 = Agent 挂载 ∩ 启用 ∩ 已发布 ∩ 会话用户可用（本人或已公开），注册和每次调用时都按会话用户重新计算
 * 3. 调用时以会话用户的身份正式运行线上版本（与「运行」按钮相同，运行记录里可以查到），等待运行结束后把输出返回给模型：
 *    运行失败、停止、超时（{@link YudaoAiProperties.Session.Tool#getWorkflowTimeoutSeconds()}，超时后停止这次运行）作为工具错误返回；
 *    运行到人工确认节点时不再等待，告诉模型运行编号，由用户到运行记录中处理
 * 4. 只在会话运行时提供：工作流「Agent」节点只装配固定的几个提供方，不会出现「工作流 → Agent → 工作流」的嵌套
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowToolProvider implements AiToolProvider {

    /**
     * 工具名前缀：后接工作流编号
     */
    public static final String NAME_PREFIX = "workflow_";
    /**
     * 工具标题前缀：后接工作流名称
     */
    static final String TITLE_PREFIX = "工作流 · ";
    /**
     * 等待运行结束时，查询运行状态的间隔
     */
    static final long POLL_INTERVAL_MS = 500L;
    /**
     * 工作流说明在工具描述里的最大字数
     */
    private static final int DESCRIPTION_MAX_LENGTH = 200;

    @Resource
    private AiWorkflowService workflowService;
    @Resource
    private AiWorkflowRunService workflowRunService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (WorkflowTool tool : getWorkflowTools(context)) {
            context.getToolTitles().put(tool.getName(), tool.getTitle());
            callbacks.add(new WorkflowToolCallback(context, tool));
        }
        return callbacks;
    }

    /**
     * 本次回复可调用的工作流工具：按挂载顺序；线上版本缺失的跳过
     *
     * @param context 工具上下文
     * @return 工作流工具列表
     */
    List<WorkflowTool> getWorkflowTools(AiToolContext context) {
        return TenantUtils.execute(context.getTenantId(), () -> {
            List<WorkflowTool> tools = new ArrayList<>();
            for (AiWorkflowDO workflow : getUsableWorkflowList(context)) {
                AiWorkflowVersionDO version = workflowService.getWorkflowVersion(workflow.getId(), workflow.getVersion());
                if (version == null) {
                    log.warn("[getWorkflowTools][工作流({}) 的线上版本({}) 不存在，已跳过]", workflow.getId(), workflow.getVersion());
                    continue;
                }
                tools.add(buildWorkflowTool(workflow, version.getGraph()));
            }
            return tools;
        });
    }

    /**
     * 本次回复可调用的工作流：Agent 开启工作流并挂载 ∩ 启用 ∩ 已发布 ∩ 会话用户可用；按挂载顺序，编号重复时只保留一个
     */
    private List<AiWorkflowDO> getUsableWorkflowList(AiToolContext context) {
        AiAgentDO agent = context.getAgent();
        if (agent == null || !Boolean.TRUE.equals(agent.getWorkflowEnabled()) || CollUtil.isEmpty(agent.getWorkflowIds())) {
            return Collections.emptyList();
        }
        Map<Long, AiWorkflowDO> workflowMap = workflowService.getWorkflowMap(agent.getWorkflowIds());
        List<AiWorkflowDO> result = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(agent.getWorkflowIds())) {
            AiWorkflowDO workflow = workflowMap.get(id);
            if (AiWorkflowService.isWorkflowUsable(workflow, context.getUserId())) {
                result.add(workflow);
            }
        }
        return result;
    }

    /**
     * 构建工作流工具：入参取开始节点的参数
     *
     * @param workflow 工作流
     * @param graph    线上版本的图
     * @return 工作流工具
     */
    static WorkflowTool buildWorkflowTool(AiWorkflowDO workflow, String graph) {
        // 1. 入参 Schema：开始节点的参数都按字符串描述，必填的列入 required
        List<StartParameter> parameters = getStartParameters(graph);
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (StartParameter parameter : parameters) {
            Map<String, Object> property = new LinkedHashMap<>();
            property.put("type", "string");
            property.put("description", "工作流参数 " + parameter.getName());
            properties.put(parameter.getName(), property);
            if (parameter.isRequired()) {
                required.add(parameter.getName());
            }
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        // 2. 描述：工作流名称、说明
        StringBuilder description = new StringBuilder("运行工作流「").append(workflow.getName()).append("」");
        if (StrUtil.isNotBlank(workflow.getRemark())) {
            description.append("：").append(StrUtil.maxLength(workflow.getRemark().trim(), DESCRIPTION_MAX_LENGTH));
        }
        description.append("。按参数调用，等待运行结束后返回工作流的输出");
        return new WorkflowTool(NAME_PREFIX + workflow.getId(), TITLE_PREFIX + workflow.getName(),
                description.toString(), JsonUtils.toJsonString(schema), workflow.getId(),
                convertList(parameters, StartParameter::getName));
    }

    /**
     * 读取开始节点的参数：参数名去掉首尾空格，空名、重复的跳过
     */
    private static List<StartParameter> getStartParameters(String graph) {
        AiWorkflowRunGraph.Node startNode = AiWorkflowGraphParser.findStartNode(graph);
        JSONArray items = startNode != null ? startNode.getConfig().getJSONArray(CONFIG_PARAMETERS) : null;
        if (items == null) {
            return Collections.emptyList();
        }
        Map<String, StartParameter> parameters = new LinkedHashMap<>();
        for (Object item : items) {
            if (!(item instanceof JSONObject)) {
                continue;
            }
            JSONObject itemObj = (JSONObject) item;
            String name = StrUtil.trim(itemObj.getString(CONFIG_NAME));
            if (StrUtil.isNotEmpty(name)) {
                parameters.putIfAbsent(name, new StartParameter(name, itemObj.getBooleanValue(CONFIG_REQUIRED)));
            }
        }
        return new ArrayList<>(parameters.values());
    }

    /**
     * 运行工作流并等待结束
     *
     * @param context 工具上下文
     * @param tool    工作流工具
     * @param args    模型传入的参数，可为空
     * @return 返回给模型的文本
     * @throws IllegalStateException 不能运行、运行失败、停止、超时：作为工具错误返回给模型
     */
    String execute(AiToolContext context, WorkflowTool tool, Map<String, Object> args) {
        return TenantUtils.execute(context.getTenantId(), () -> {
            // 1.1 复核可用：调用时按会话用户重新计算
            AiWorkflowDO workflow = workflowService.getWorkflow(tool.getWorkflowId());
            if (!AiWorkflowService.isWorkflowUsable(workflow, context.getUserId())) {
                throw new IllegalStateException("工作流已删除、停用、取消公开或还没有发布，不能运行");
            }
            // 1.2 调用参数：只传开始节点声明的参数，必填校验由开始节点负责
            Map<String, Object> inputs = new LinkedHashMap<>();
            if (args != null) {
                tool.getParameterNames().stream().filter(args::containsKey).forEach(name -> inputs.put(name, args.get(name)));
            }

            // 2. 以会话用户的身份正式运行线上版本
            Long runId;
            try {
                runId = workflowRunService.executeWorkflow(workflow.getId(), inputs, context.getUserId());
            } catch (ServiceException e) {
                throw new IllegalStateException(e.getMessage());
            }

            // 3. 等待运行结束：超时、被中断（回复停止）时停止这次运行
            int timeoutSeconds = aiProperties.getSession().getTool().getWorkflowTimeoutSeconds();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
            Integer status = workflowRunService.getWorkflowRunStatus(runId);
            while (AiWorkflowRunStatusEnum.isRunning(status)) {
                if (System.nanoTime() - deadline >= 0) {
                    throw new IllegalStateException(StrUtil.format("工作流运行超过 {} 秒没有结束，{}（运行编号 {}）", timeoutSeconds,
                            stopRunQuietly(runId) ? "已停止" : "停止未成功，请到「工作流 → 运行记录」中查看", runId));
                }
                try {
                    Thread.sleep(POLL_INTERVAL_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    stopRunAsync(context.getTenantId(), runId);
                    throw new IllegalStateException(StrUtil.format("回复已停止，已请求停止工作流运行，结果以运行记录为准（运行编号 {}）", runId));
                }
                status = workflowRunService.getWorkflowRunStatus(runId);
            }

            // 4. 返回结果
            return buildResult(workflowRunService.validateWorkflowRunExists(runId));
        });
    }

    /**
     * 按运行结果构建返回给模型的文本
     *
     * @param run 已结束或等待确认的运行
     * @return 返回给模型的文本
     * @throws IllegalStateException 运行失败、已停止
     */
    static String buildResult(AiWorkflowRunDO run) {
        if (AiWorkflowRunStatusEnum.SUCCESS.getStatus().equals(run.getStatus())) {
            return StrUtil.format("工作流运行成功（运行编号 {}），输出：{}", run.getId(),
                    JsonUtils.toJsonString(run.getOutputs() != null ? run.getOutputs() : Collections.emptyMap()));
        }
        if (AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus())) {
            return StrUtil.format("工作流运行到人工确认节点，正在等待确认（运行编号 {}）。请告诉用户到「工作流 → 运行记录」中处理，"
                    + "确认后工作流会继续运行；这次调用不会等到最终结果", run.getId());
        }
        if (AiWorkflowRunStatusEnum.CANCELED.getStatus().equals(run.getStatus())) {
            throw new IllegalStateException(StrUtil.format("工作流运行已停止（运行编号 {}）", run.getId()));
        }
        throw new IllegalStateException(StrUtil.format("工作流运行失败（运行编号 {}）：{}", run.getId(),
                StrUtil.blankToDefault(run.getErrorMessage(), "未知原因")));
    }

    /**
     * 停止运行：已结束（先到者生效）等失败只记录日志
     *
     * @return 是否停止成功
     */
    private boolean stopRunQuietly(Long runId) {
        try {
            workflowRunService.stopWorkflowRun(runId);
            return true;
        } catch (Exception e) {
            log.warn("[stopRunQuietly][停止工作流运行({}) 失败：{}]", runId, e.getMessage());
            return false;
        }
    }

    /**
     * 回复停止时，在独立线程里停止运行
     *
     * 回复停止时，运行时会中断工具线程；带着中断标志访问数据库会失败，清除标志后同步停止也可能再被中断，
     * 运行就停不下来，因此不在工具线程里停止。
     * 不等待停止结果：成功、失败都记录日志，最终状态以运行记录为准
     */
    private void stopRunAsync(Long tenantId, Long runId) {
        CompletableFuture.runAsync(() -> TenantUtils.execute(tenantId, () -> {
            if (stopRunQuietly(runId)) {
                log.info("[stopRunAsync][回复已停止，工作流运行({}) 已停止]", runId);
            }
        }));
    }

    /**
     * 开始节点的参数
     */
    @Getter
    @RequiredArgsConstructor
    private static class StartParameter {

        /**
         * 参数名
         */
        private final String name;
        /**
         * 是否必填
         */
        private final boolean required;

    }

    /**
     * 工作流工具：装配时按线上版本构建，各引擎的回调共用
     */
    @Getter
    @RequiredArgsConstructor
    static class WorkflowTool {

        /**
         * 工具名：workflow_{编号}
         */
        private final String name;
        /**
         * 工具标题：工作流 · 名称
         */
        private final String title;
        /**
         * 工具描述
         */
        private final String description;
        /**
         * 入参 JSON Schema
         */
        private final String inputSchema;
        /**
         * 工作流编号
         */
        private final Long workflowId;
        /**
         * 开始节点的参数名：调用时只传这些参数
         */
        private final List<String> parameterNames;

    }

    /**
     * 工作流工具回调：失败时抛出 {@link ToolExecutionException}，由工具循环把原因返回给模型
     */
    private class WorkflowToolCallback implements ToolCallback {

        /**
         * 本轮回复的工具上下文
         */
        private final AiToolContext context;
        /**
         * 工作流工具
         */
        private final WorkflowTool tool;
        /**
         * 工具定义
         */
        @Getter
        private final ToolDefinition toolDefinition;

        private WorkflowToolCallback(AiToolContext context, WorkflowTool tool) {
            this.context = context;
            this.tool = tool;
            this.toolDefinition = ToolDefinition.builder().name(tool.getName()).description(tool.getDescription())
                    .inputSchema(tool.getInputSchema()).build();
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            return call(toolInput);
        }

        @Override
        public String call(String toolInput) {
            try {
                return execute(context, tool, JsonUtils.parseMap(StrUtil.blankToDefault(toolInput, "{}")));
            } catch (IllegalStateException e) {
                log.warn("[call][工作流工具({}) 执行失败：{}]", tool.getName(), e.getMessage());
                throw new ToolExecutionException(toolDefinition, e);
            }
        }

    }

}
