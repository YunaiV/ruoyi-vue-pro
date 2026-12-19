package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import io.agentscope.core.state.AgentState;
import io.agentscope.core.state.InMemoryAgentStateStore;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallInterceptor;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.ToolkitConfig;
import io.agentscope.core.tool.search.KeywordToolSearchStrategy;
import io.agentscope.core.tool.search.ToolSearchMiddleware;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.context.ContextPolicy;
import io.agentscope.harness.agent.context.ContextTokenEstimator;
import io.agentscope.harness.agent.filesystem.remote.RemoteFilesystem;
import io.agentscope.harness.agent.filesystem.remote.store.InMemoryStore;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * AgentScope HarnessAgent 的构建工厂：会话回复、工作流 Agent 节点共用同一个内核，每次执行新建一个实例
 *
 * 1. 状态：显式传入本次执行新建的 {@link InMemoryAgentStateStore}，预置平台按现有规则重建的历史；执行结束即丢弃，
 *    不使用 Harness 默认的 JSON 文件存储，也不写线程日志（journal）
 * 2. 原生能力逐项关闭：压缩与超窗恢复（压缩只在回复开始前由平台执行）、工具结果落盘、重复失败守卫、工作区上下文、@路径展开、
 *    长期记忆、子 Agent、消息总线与异步工具、联网工具、Shell、文件工具、tools.json、框架技能；
 *    只按调用方的开关启用任务清单（todo_write）与工具检索（tool_search）。
 *    框架技能整体禁用（skillsEnabled(false)）：disableDefaultWorkspaceSkills 只去掉命名空间文件系统那一层，
 *    工作区目录下的 skills 仍会被扫描，因此工作区用本进程独占的空目录；禁用后技能清单为空、不进系统指令，
 *    平台技能仍由平台工具 read_skill 提供。框架若仍注册技能加载工具，它不是平台工具，由拦截器拒绝执行
 * 3. 宿主不落盘：工作区目录只用于满足构建校验，文件系统换成本次执行独占的内存实现；框架固定的约定材料不进入请求，
 *    上下文预算由平台估算，Harness 不再按自己的估算裁剪或拒绝请求
 * 4. 权限白名单：模式为 {@link PermissionMode#DONT_ASK}，只放行调用方登记的原生工具，其它原生工具一律拒绝，不会进入框架自己的确认；
 *    平台工具不是 ToolBase，框架一律放行，由平台闸门（{@link cn.iocoder.yudao.module.ai1.tool.AiToolCallbackRecorder}）把关
 * 5. 工具逐次拦截：调用方的 {@link ToolCallInterceptor} 挂在 Toolkit 配置上，Harness 拷贝 Toolkit 时保留，原生工具与平台工具都经过它；
 *    同一批工具逐个执行
 *
 * @author 芋道源码
 */
public class AiHarnessAgentFactory {

    /**
     * 预置状态在内存存储里的键：主线程的 AgentState，见 io.agentscope.core.agent.ThreadKey#stateEntry
     */
    static final String AGENT_STATE_KEY = "agent_state";

    /**
     * 权限规则的来源标识
     */
    private static final String PERMISSION_SOURCE = "ai1";

    /**
     * 工作区目录：只用于满足 Harness 的构建校验（必须是已存在的目录），不读写其中的文件，不存放会话与业务数据。
     * 按进程只创建一个空的临时子目录，不直接使用共享的临时目录：Harness 会无条件扫描工作区下的 skills（没有开关），
     * 共享临时目录里其它程序写入的 skills 会让框架注册技能加载工具、把它的定义随请求发给模型
     */
    static final Path WORKSPACE = createWorkspace();

    /**
     * 上下文预算由平台负责：Harness 的估算恒为 0，不会因自己的估算省略材料或拒绝请求
     */
    private static final ContextPolicy CONTEXT_POLICY = new ContextPolicy(0, 0, 0,
            input -> new ContextTokenEstimator.Estimate(0, "ai1-platform-budget", false), manifest -> { });

    /**
     * 构建 HarnessAgent，并把历史预置进本次执行的内存状态存储
     *
     * @param spec 构建参数
     * @return HarnessAgent；调用方用完后关闭
     */
    public static HarnessAgent build(Spec spec) {
        return build(spec, WORKSPACE);
    }

    /**
     * 构建 HarnessAgent：指定工作区目录，单测用它隔离宿主的临时目录
     *
     * @param spec      构建参数
     * @param workspace 工作区目录：必须已存在，不读写其中的文件
     * @return HarnessAgent；调用方用完后关闭
     */
    static HarnessAgent build(Spec spec, Path workspace) {
        // 1. Toolkit：同一批工具逐个执行，逐次拦截
        ToolkitConfig.Builder toolkitConfig = ToolkitConfig.builder().parallel(false);
        if (spec.getInterceptor() != null) {
            toolkitConfig.interceptor(spec.getInterceptor());
        }
        Toolkit toolkit = new Toolkit(toolkitConfig.build());
        for (AgentTool tool : spec.getTools()) {
            toolkit.registerAgentTool(tool);
        }
        List<MiddlewareBase> middlewares = new ArrayList<>(spec.getMiddlewares());
        // 工具检索：有延迟加载的工具时注册原生 tool_search，这些工具检索到之后才发给模型；其它工具始终可见
        if (CollUtil.isNotEmpty(spec.getDeferredToolNames())) {
            Set<String> alwaysVisible = new HashSet<>(spec.getNativeToolNames());
            for (AgentTool tool : spec.getTools()) {
                if (!spec.getDeferredToolNames().contains(tool.getName())) {
                    alwaysVisible.add(tool.getName());
                }
            }
            // 走普通的函数调用（FUNCTION）协议，不依赖供应商的原生延迟加载，各模型的请求形态一致
            middlewares.add(new ToolSearchMiddleware(toolkit, new KeywordToolSearchStrategy(), alwaysVisible, false));
        }

        // 2. 状态：本次执行独占的内存存储，预置历史
        InMemoryAgentStateStore stateStore = new InMemoryAgentStateStore();
        stateStore.save(spec.getUserId(), spec.getSessionId(), AGENT_STATE_KEY, AgentState.builder()
                .userId(spec.getUserId()).sessionId(spec.getSessionId()).threadId(RuntimeContext.PRIMARY_THREAD_ID)
                .context(new ArrayList<>(spec.getHistory())).build());

        // 3. 文件系统：内存实现；放一份空的 AGENTS.md，构建校验不再告警
        RemoteFilesystem filesystem = new RemoteFilesystem(new InMemoryStore());
        filesystem.write(RuntimeContext.empty(), "AGENTS.md", "");

        // 4. 构建：原生能力逐项关闭，只启用调用方开启的
        HarnessAgent.Builder builder = HarnessAgent.builder().name(spec.getName()).agentId(spec.getName())
                .sysPrompt(spec.getSysPrompt()).model(spec.getModel()).generateOptions(spec.getGenerateOptions())
                .toolkit(toolkit).maxIters(spec.getMaxIters())
                // 模型调用只尝试一次：重试由业务侧决定，避免重复计费
                .maxRetries(1)
                .stateStore(stateStore).journalEnabled(false).enablePendingToolRecovery(false)
                .permissionContext(buildPermissionContext(spec.getNativeToolNames()))
                .workspace(workspace).abstractFilesystem(filesystem)
                .contextPolicy(CONTEXT_POLICY)
                .disableCompaction().disableToolResultEviction().disableRepeatedFailureGuard()
                .disableWorkspaceContext().disableAtPathExpansion().disableToolsConfig()
                .disableMemoryTools().disableMemoryHooks().disableTranscript()
                .disableSubagents().disableDynamicSubagents().executionHostHandlesAsyncWork()
                .disableWebTools().disableShellTool().disableFilesystemTools()
                .disableDefaultWorkspaceSkills().disableDynamicSkills().skillsEnabled(false)
                .enableTaskList(spec.isTaskListEnabled())
                // 框架固定的约定材料不进入请求：平台系统指令原样送达
                .middleware(new AiHarnessConventionsFilter());
        for (MiddlewareBase middleware : middlewares) {
            builder.middleware(middleware);
        }
        return builder.build();
    }

    /**
     * 创建本进程独占的空工作区目录：退出时删除（目录为空才能删除，Harness 不往里写文件）
     */
    private static Path createWorkspace() {
        try {
            Path workspace = Files.createTempDirectory("ai1-harness-workspace-");
            workspace.toFile().deleteOnExit();
            return workspace;
        } catch (IOException e) {
            throw new IllegalStateException("创建 HarnessAgent 工作区目录失败", e);
        }
    }

    /**
     * 本次执行的运行上下文：会话、用户与预置状态一致
     */
    public static RuntimeContext buildRuntimeContext(Spec spec) {
        return RuntimeContext.builder().sessionId(spec.getSessionId()).userId(spec.getUserId()).build();
    }

    /**
     * 权限白名单：只放行登记的原生工具；其它原生工具按 DONT_ASK 直接拒绝
     */
    static PermissionContextState buildPermissionContext(Collection<String> nativeToolNames) {
        PermissionContextState.Builder builder = PermissionContextState.builder().mode(PermissionMode.DONT_ASK);
        for (String toolName : nativeToolNames) {
            builder.addAllowRule(toolName, new PermissionRule(toolName, null, PermissionBehavior.ALLOW, PERMISSION_SOURCE));
        }
        return builder.build();
    }

    /**
     * 构建参数
     */
    @Data
    @Accessors(chain = true)
    public static class Spec {

        /**
         * Agent 名称：同时作为 agentId；回放的历史消息不依赖它
         */
        private String name;
        /**
         * 系统指令
         */
        private String sysPrompt;
        /**
         * 模型：外层是请求日志采集
         */
        private Model model;
        /**
         * 模型参数
         */
        private GenerateOptions generateOptions;
        /**
         * 平台工具：已由平台记录器或节点限额包装
         */
        private List<AgentTool> tools = Collections.emptyList();
        /**
         * 原生工具白名单：启用的原生工具名
         */
        private List<String> nativeToolNames = Collections.emptyList();
        /**
         * 延迟加载的平台工具名：不直接发给模型，经原生 tool_search 检索到后才可见；为空时不启用工具检索
         */
        private Collection<String> deferredToolNames = Collections.emptyList();
        /**
         * 是否启用原生任务清单 todo_write
         */
        private boolean taskListEnabled;
        /**
         * 工具调用拦截器，可为空
         */
        private ToolCallInterceptor interceptor;
        /**
         * 平台中间件：回合规则等
         */
        private List<MiddlewareBase> middlewares = Collections.emptyList();
        /**
         * 最大迭代轮数兜底
         */
        private int maxIters;
        /**
         * 预置的历史消息：按平台的回放规则重建，不含本次输入
         */
        private List<Msg> history = Collections.emptyList();
        /**
         * 用户编号
         */
        private String userId;
        /**
         * 会话编号：会话回复是会话编号，工作流节点是运行编号
         */
        private String sessionId;

        public Spec setHistory(List<Msg> history) {
            this.history = CollUtil.isEmpty(history) ? Collections.<Msg>emptyList() : history;
            return this;
        }

    }

}
