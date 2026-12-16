package cn.iocoder.yudao.module.ai1.tool.custom;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai1.service.tool.AiToolService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 自定义工具提供者：把 Agent 绑定的工具（工具管理菜单）桥接为 Spring AI ToolCallback
 *
 * 1. 工具名：工具标识；入参：工具配置的 JSON Schema，为空时使用空的 object Schema
 * 2. 执行前按会话用户复查（启用，且本人所有或已公开）；调用落地走 {@link AiToolService#executeTool}
 * 3. 需要用户确认的工具登记到 {@link AiToolContext#getConfirmToolNames()}，由运行时在执行前暂停
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiCustomToolProvider implements AiToolProvider {

    /**
     * 空的入参 Schema
     */
    private static final String EMPTY_INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{}}";

    @Resource
    private AiToolService toolService;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        AiAgentDO agent = context.getAgent();
        // TODO @AI：!Boolean.TRUE.equals(agent.getToolEnabled()) 类似这种，尽量去掉；因为一般我们都有默认值的。。。不要取反这种；
        if (!Boolean.TRUE.equals(agent.getToolEnabled()) || CollUtil.isEmpty(agent.getToolIds())) {
            return Collections.emptyList();
        }
        List<ToolCallback> callbacks = new ArrayList<>();
        for (AiToolDO tool : toolService.getUsableToolList(agent, context.getUserId())) {
            context.getToolTitles().put(tool.getCode(), "工具 · " + tool.getName());
            if (Boolean.TRUE.equals(tool.getNeedConfirm())) {
                context.getConfirmToolNames().add(tool.getCode());
            }
            callbacks.add(new CustomToolCallback(context, tool));
        }
        return callbacks;
    }

    /**
     * 自定义工具回调：失败时抛出 {@link ToolExecutionException}，由工具循环把原因返回给模型
     */
    @RequiredArgsConstructor
    private class CustomToolCallback implements ToolCallback {

        /**
         * 本轮回复的工具上下文
         */
        private final AiToolContext context;
        /**
         * 工具：定义取装配时的配置，执行时按编号读取最新配置
         */
        private final AiToolDO tool;

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder().name(tool.getCode()).description(tool.getDescription())
                    .inputSchema(StrUtil.blankToDefault(tool.getInputSchema(), EMPTY_INPUT_SCHEMA)).build();
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            return call(toolInput);
        }

        @Override
        public String call(String toolInput) {
            try {
                // 每次调用都复查最新状态（工具启用且可见），并使用最新的配置执行
                return TenantUtils.execute(context.getTenantId(), () -> {
                    AiToolDO latest = CollUtil.findOne(toolService.getUsableToolList(context.getAgent(), context.getUserId()),
                            item -> item.getId().equals(tool.getId()));
                    if (latest == null) {
                        throw new IllegalStateException("工具已删除、禁用或不再对你可见");
                    }
                    return toolService.executeTool(latest, toolInput);
                });
            } catch (ServiceException | IllegalStateException e) {
                // 作为工具错误返回给模型，由模型决定是否重试
                log.warn("[call][工具({}) 执行失败：{}]", tool.getCode(), e.getMessage());
                throw new ToolExecutionException(getToolDefinition(), e);
            }
        }

    }

}
