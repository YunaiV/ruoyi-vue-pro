package cn.iocoder.yudao.module.ai1.service.session.runtime;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.harness.agent.context.ContextItem;
import io.agentscope.harness.agent.context.WorkspaceContextMaterials;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 去掉 Harness 固定注入的约定材料（context-conventions）：平台的系统指令原样送达模型，不多占输入 Token，
 * 也不让模型按没有启用的能力（计划文件、工作区材料等）行事
 *
 * Harness 的 ContextConventionsMiddleware 总会安装，在每次调用重置工作区材料并登记约定；本中间件排在它之后，只移除这一项，
 * 其它中间件登记的材料（例如任务清单）保留
 *
 * @author 芋道源码
 */
public class AiHarnessConventionsFilter implements MiddlewareBase {

    /**
     * 约定材料的来源标识，见 io.agentscope.harness.agent.middleware.ContextConventionsMiddleware
     */
    static final String CONVENTIONS_SOURCE_ID = "harness:context-conventions";

    @Override
    public Set<ExtensionPoint> activePoints() {
        return EnumSet.of(ExtensionPoint.ON_SYSTEM_PROMPT);
    }

    @Override
    public int order() {
        // 数值越小越靠内：排在约定中间件（Integer.MAX_VALUE - 1000）之后执行
        return 0;
    }

    @Override
    public Mono<String> onSystemPrompt(Agent agent, RuntimeContext ctx, String currentPrompt) {
        return Mono.fromSupplier(() -> {
            WorkspaceContextMaterials materials = ctx != null ? ctx.get(WorkspaceContextMaterials.class) : null;
            if (materials == null) {
                return currentPrompt;
            }
            List<ContextItem> items = new ArrayList<>(materials.items().size());
            for (ContextItem item : materials.items()) {
                if (!CONVENTIONS_SOURCE_ID.equals(item.sourceId())) {
                    items.add(item);
                }
            }
            ctx.put(WorkspaceContextMaterials.class, new WorkspaceContextMaterials(items));
            return currentPrompt;
        });
    }

}
