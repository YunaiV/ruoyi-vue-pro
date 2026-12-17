package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai1.tool.AiHarnessToolInterceptor;
import cn.iocoder.yudao.module.ai1.tool.AiToolCallbackRecorder;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolSearchNativeTool;
import cn.iocoder.yudao.module.ai1.tool.todo.AiTodoWriteNativeTool;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.harness.agent.HarnessAgent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiHarnessAgentFactory} 的真实 SDK 离线测试：用脚本化假模型驱动真实的 HarnessAgent，
 * 验证历史预置、系统指令原样送达、原生默认能力关闭（含工作区目录下的框架技能）、宿主不落盘，
 * 以及原生工具（todo_write、tool_search）逐次经平台闸门
 *
 * @author 芋道源码
 */
public class AiHarnessAgentFactoryTest {

    private static final String SYSTEM_PROMPT = "你是测试助手";

    @Test
    public void testBuild_presetHistoryAndExactRequest() {
        // 准备：历史一问一答 + 本次提问，一个平台工具
        ScriptedModel model = new ScriptedModel();
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        List<Msg> history = Arrays.asList(AiChatUtils.buildUserMsg("历史提问"), buildAssistantMsg("历史回答"));
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context, Collections.<AiHarnessNativeTool>emptyList(), 10)
                .setHistory(history);

        // 调用
        Msg reply = call(spec, "本次提问");

        // 断言：只请求一次模型，系统指令原样（没有框架的约定材料），历史在本次提问之前
        assertEquals("完成", AiChatUtils.getText(reply));
        assertEquals(1, model.requests.size());
        List<Msg> messages = model.requests.get(0);
        assertEquals(4, messages.size(), String.valueOf(messages));
        assertEquals(MsgRole.SYSTEM, messages.get(0).getRole());
        assertEquals(SYSTEM_PROMPT, AiChatUtils.getText(messages.get(0)));
        assertEquals("历史提问", AiChatUtils.getText(messages.get(1)));
        assertEquals(MsgRole.ASSISTANT, messages.get(2).getRole());
        assertEquals("历史回答", AiChatUtils.getText(messages.get(2)));
        assertEquals("本次提问", AiChatUtils.getText(messages.get(3)));
        // 断言：原生默认能力全部关闭，只有平台工具
        assertEquals(Collections.singletonList("echo"), model.toolNames.get(0));
    }

    @Test
    public void testBuild_noHostWrites() {
        // 准备：记录工作区（临时目录）与用户目录下框架相关的条目
        Set<String> tmpBefore = listFrameworkEntries(new File(System.getProperty("java.io.tmpdir")));
        File home = new File(System.getProperty("user.home"), ".agentscope");
        long homeModified = home.exists() ? home.lastModified() : -1;
        ScriptedModel model = new ScriptedModel(todoWrite("call_1", todo("查资料", "in_progress")));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(buildTodoTool()), 10).setTaskListEnabled(true);

        // 调用：含一次原生工具调用
        call(spec, "开始");

        // 断言：宿主上没有新增框架的状态、日志、技能缓存等文件
        assertEquals(tmpBefore, listFrameworkEntries(new File(System.getProperty("java.io.tmpdir"))));
        assertEquals(homeModified, home.exists() ? home.lastModified() : -1);
    }

    @Test
    public void testTodoWrite_recordedThroughPlatformGate() {
        // 准备：启用任务清单，模型先写清单再回答
        ScriptedModel model = new ScriptedModel(todoWrite("call_1", todo("查资料", "in_progress"), todo("写报告", null)));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(buildTodoTool()), 10).setTaskListEnabled(true);

        // 调用
        call(spec, "开始");

        // 断言：请求里只有平台工具与 todo_write
        assertEquals(new HashSet<>(Arrays.asList("echo", "todo_write")), new HashSet<>(model.toolNames.get(0)));
        // 断言：原生工具经记录器登记分块，名称、标题、清单与切换前一致
        List<AiSessionMessageDO.ToolCall> toolCalls = getToolCalls(buffer);
        assertEquals(1, toolCalls.size());
        AiSessionMessageDO.ToolCall toolCall = toolCalls.get(0);
        assertEquals("todo_write", toolCall.getName());
        assertEquals("更新任务", toolCall.getTitle());
        assertNull(toolCall.getError());
        assertNotNull(toolCall.getTodos());
        assertEquals(2, toolCall.getTodos().size());
        assertEquals("查资料", toolCall.getTodos().get(0).getContent());
        assertEquals("in_progress", toolCall.getTodos().get(0).getStatus());
        assertEquals("pending", toolCall.getTodos().get(1).getStatus());
        // 断言：模型收到原生工具的成功结果
        assertFalse(model.toolResults.isEmpty());
    }

    @Test
    public void testTodoWrite_budgetExceededNotExecuted() {
        // 准备：清单超过 20 项
        Map<String, Object>[] todos = newTodoArray(21);
        for (int i = 0; i < todos.length; i++) {
            todos[i] = todo("任务" + i, "pending");
        }
        ScriptedModel model = new ScriptedModel(todoWrite("call_1", todos));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(buildTodoTool()), 10).setTaskListEnabled(true);

        // 调用
        call(spec, "开始");

        // 断言：平台预算拒绝，分块记为失败且不带清单；原因作为工具结果返回给模型
        List<AiSessionMessageDO.ToolCall> toolCalls = getToolCalls(buffer);
        assertEquals(1, toolCalls.size());
        assertEquals("任务最多 20 项", toolCalls.get(0).getError());
        assertNull(toolCalls.get(0).getTodos());
        assertEquals(Collections.singletonList("任务最多 20 项"), model.toolResults);
    }

    @Test
    public void testNativeTool_notWhitelistedDenied() {
        // 准备：框架注册了 todo_write，但平台没有登记（不在白名单、拦截器也不认）
        ScriptedModel model = new ScriptedModel(todoWrite("call_1", todo("查资料", "in_progress")));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>emptyList(), 10).setTaskListEnabled(true);

        // 调用
        call(spec, "开始");

        // 断言：没有执行、没有登记分块；模型收到拒绝结果
        assertTrue(getToolCalls(buffer).isEmpty());
        assertEquals(1, model.toolResults.size());
        assertFalse(model.toolResults.get(0).isEmpty());
    }

    @Test
    public void testNativeTool_maxCallsPerReplyApplies() {
        // 准备：每条回复最多 1 次工具调用；模型先调用平台工具，再调用 todo_write
        ScriptedModel model = new ScriptedModel(
                Collections.<ContentBlock>singletonList(toolUse("call_1", "echo", new HashMap<String, Object>())),
                todoWrite("call_2", todo("查资料", "in_progress")));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(buildTodoTool()), 1).setTaskListEnabled(true);

        // 调用
        call(spec, "开始");

        // 断言：第二次（原生工具）超出上限，不执行，登记失败
        List<AiSessionMessageDO.ToolCall> toolCalls = getToolCalls(buffer);
        assertEquals(2, toolCalls.size());
        assertNull(toolCalls.get(0).getError());
        assertEquals("todo_write", toolCalls.get(1).getName());
        assertTrue(toolCalls.get(1).getError().contains("调用次数已达上限"), toolCalls.get(1).getError());
        assertNull(toolCalls.get(1).getTodos());
    }

    @Test
    public void testToolSearch_deferredToolsVisibleAfterSearch() {
        // 准备：一个延迟加载的工具；模型先检索，再调用检索到的工具
        Map<String, Object> query = new HashMap<>();
        query.put("query", "weather");
        ScriptedModel model = new ScriptedModel(
                Collections.<ContentBlock>singletonList(toolUse("call_1", "tool_search", query)),
                Collections.<ContentBlock>singletonList(toolUse("call_2", "weather__get", new HashMap<String, Object>())));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        context.getDeferredToolNames().add("weather__get");
        context.getToolTitles().put("mcp_tool_search", "检索 MCP 工具");
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(AiMcpToolSearchNativeTool.INSTANCE), 10,
                new EchoTool("echo", "回显"), new EchoTool("weather__get", "查询天气 weather"));
        spec.setDeferredToolNames(context.getDeferredToolNames());

        // 调用
        call(spec, "北京天气");

        // 断言：首次请求不含延迟加载的工具，检索之后可见
        assertEquals(3, model.toolNames.size());
        assertEquals(new HashSet<>(Arrays.asList("echo", "tool_search")), new HashSet<>(model.toolNames.get(0)));
        assertTrue(model.toolNames.get(1).contains("weather__get"), String.valueOf(model.toolNames.get(1)));
        // 断言：检索按切换前的名称与标题登记分块，检索到的工具照常执行
        List<AiSessionMessageDO.ToolCall> toolCalls = getToolCalls(buffer);
        assertEquals(2, toolCalls.size());
        assertEquals("mcp_tool_search", toolCalls.get(0).getName());
        assertEquals("检索 MCP 工具", toolCalls.get(0).getTitle());
        assertNull(toolCalls.get(0).getError());
        assertTrue(toolCalls.get(0).getOutput().contains("weather__get"), toolCalls.get(0).getOutput());
        assertEquals("weather__get", toolCalls.get(1).getName());
        assertEquals("weather__get:1", toolCalls.get(1).getOutput());
    }

    @Test
    public void testBuild_workspaceSkillsDisabled(@TempDir Path workspace) throws Exception {
        // 准备：本次独占的工作区下有一份技能（模拟宿主临时目录 skills 被其它程序写入），不触碰共享的临时目录
        Path skillDir = Files.createDirectories(workspace.resolve("skills").resolve("host_demo"));
        Files.write(skillDir.resolve("SKILL.md"), ("---\nname: host_demo\ndescription: 宿主目录里的技能\n---\n"
                + "技能正文：不应被加载").getBytes(StandardCharsets.UTF_8));
        assertTrue(new FileSystemSkillRepository(workspace.resolve("skills")).getAllSkillNames().contains("host_demo"));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("skillId", "host_demo");
        input.put("path", "SKILL.md");
        ScriptedModel model = new ScriptedModel(
                Collections.<ContentBlock>singletonList(toolUse("call_1", "load_skill_through_path", input)));
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context, Collections.<AiHarnessNativeTool>emptyList(), 10);

        // 调用：模型尝试加载框架技能
        call(spec, "开始", workspace);

        // 断言：系统指令原样，没有框架的技能清单
        assertEquals(SYSTEM_PROMPT, AiChatUtils.getText(model.requests.get(0).get(0)));
        for (List<Msg> request : model.requests) {
            for (Msg message : request) {
                assertFalse(AiChatUtils.getText(message).contains("host_demo"), AiChatUtils.getText(message));
            }
        }
        // 断言：框架技能没有被加载，也没有登记分块；模型收到拒绝结果，不含技能正文
        assertTrue(getToolCalls(buffer).isEmpty());
        assertEquals(1, model.toolResults.size());
        assertFalse(model.toolResults.get(0).contains("技能正文"), model.toolResults.get(0));
    }

    @Test
    public void testBuild_isolatedWorkspaceSendsOnlyAuthorizedTools() throws Exception {
        // 准备：默认工作区是临时目录下本进程独占的空子目录，不是共享的临时目录本身，不会读到其中的 skills
        Path workspace = AiHarnessAgentFactory.WORKSPACE;
        Path tmpdir = Paths.get(System.getProperty("java.io.tmpdir")).toRealPath();
        assertNotEquals(tmpdir, workspace.toRealPath());
        assertEquals(tmpdir, workspace.toRealPath().getParent());
        ScriptedModel model = new ScriptedModel();
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = buildContext();
        AiHarnessAgentFactory.Spec spec = buildSpec(model, buffer, context,
                Collections.<AiHarnessNativeTool>singletonList(buildTodoTool()), 10).setTaskListEnabled(true);

        // 调用：使用默认工作区
        call(spec, "开始");

        // 断言：发给模型的工具定义只有平台工具与登记的原生工具，没有框架的技能加载等未授权工具
        assertEquals(new HashSet<>(Arrays.asList("echo", "todo_write")), new HashSet<>(model.toolNames.get(0)));
        // 断言：工作区仍为空，不存放会话与业务文件
        try (Stream<Path> files = Files.list(workspace)) {
            assertEquals(0, files.count());
        }
    }

    // ========== 测试数据 ==========

    private static Msg call(AiHarnessAgentFactory.Spec spec, String input) {
        return call(spec, input, null);
    }

    private static Msg call(AiHarnessAgentFactory.Spec spec, String input, Path workspace) {
        HarnessAgent agent = workspace != null ? AiHarnessAgentFactory.build(spec, workspace) : AiHarnessAgentFactory.build(spec);
        try {
            return agent.call(Collections.singletonList(AiChatUtils.buildUserMsg(input)),
                    AiHarnessAgentFactory.buildRuntimeContext(spec)).block();
        } finally {
            agent.close();
        }
    }

    private static AiHarnessAgentFactory.Spec buildSpec(Model model, AiSessionMessagePartBuffer buffer, AiToolContext context,
                                                       List<AiHarnessNativeTool> nativeTools, int maxCalls,
                                                       AgentTool... tools) {
        List<AgentTool> platformTools = tools.length > 0 ? Arrays.asList(tools)
                : Collections.<AgentTool>singletonList(new EchoTool("echo", "回显"));
        List<String> nativeToolNames = new ArrayList<>();
        nativeTools.forEach(tool -> nativeToolNames.add(tool.getName()));
        List<AgentTool> wrappedTools = AiToolCallbackRecorder.wrap(platformTools, buffer, context, maxCalls,
                context.getToolTitles());
        return new AiHarnessAgentFactory.Spec().setName("session").setSysPrompt(SYSTEM_PROMPT).setModel(model)
                .setGenerateOptions(GenerateOptions.builder().build())
                .setTools(wrappedTools)
                .setNativeToolNames(nativeToolNames)
                .setInterceptor(new AiHarnessToolInterceptor(wrappedTools, nativeTools, buffer, context, maxCalls))
                .setMiddlewares(Collections.singletonList(new AiSessionAgentMiddleware(context)))
                .setMaxIters(20).setUserId("100").setSessionId("10");
    }

    private static AiToolContext buildContext() {
        return AiToolContext.builder().tenantId(1L).userId(100L).build();
    }

    private static AiTodoWriteNativeTool buildTodoTool() {
        AiTodoWriteNativeTool tool = new AiTodoWriteNativeTool();
        ReflectionTestUtils.setField(tool, "aiProperties", new YudaoAiProperties());
        return tool;
    }

    private static Msg buildAssistantMsg(String text) {
        return Msg.builder().role(MsgRole.ASSISTANT).name("assistant")
                .content(Collections.<ContentBlock>singletonList(TextBlock.builder().text(text).build())).build();
    }

    private static List<AiSessionMessageDO.ToolCall> getToolCalls(AiSessionMessagePartBuffer buffer) {
        List<AiSessionMessageDO.ToolCall> toolCalls = new ArrayList<>();
        for (AiSessionMessageDO.Part part : buffer.getParts()) {
            if (part.getToolCall() != null) {
                toolCalls.add(part.getToolCall());
            }
        }
        return toolCalls;
    }

    /**
     * 框架可能落盘的条目：隐藏目录、状态、日志、技能缓存、记忆等
     */
    private static Set<String> listFrameworkEntries(File dir) {
        Set<String> names = new HashSet<>();
        String[] list = dir.list();
        if (list == null) {
            return names;
        }
        for (String name : list) {
            String lower = name.toLowerCase();
            if (lower.contains("agentscope") || lower.contains("skills-cache") || lower.equals("agents.md")
                    || lower.equals("memory.md") || lower.contains("journal") || lower.equals("sessions")
                    || lower.equals(".bus") || lower.equals("knowledge")) {
                names.add(name);
            }
        }
        return names;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object>[] newTodoArray(int size) {
        return (Map<String, Object>[]) new Map[size];
    }

    @SafeVarargs
    private static List<ContentBlock> todoWrite(String id, Map<String, Object>... todos) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("todos", Arrays.asList(todos));
        return Collections.<ContentBlock>singletonList(toolUse(id, "todo_write", input));
    }

    private static Map<String, Object> todo(String content, String status) {
        Map<String, Object> todo = new LinkedHashMap<>();
        todo.put("content", content);
        if (status != null) {
            todo.put("status", status);
        }
        return todo;
    }

    private static ToolUseBlock toolUse(String id, String name, Map<String, Object> input) {
        return ToolUseBlock.builder().id(id).name(name).input(input)
                .content(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(input)).build();
    }

    /**
     * 脚本化假模型：按顺序返回给定的工具调用，脚本用完后返回文本「完成」；记录每次请求的消息、工具名与工具结果
     */
    private static class ScriptedModel implements Model {

        private final List<List<ContentBlock>> script;
        private final List<List<Msg>> requests = new ArrayList<>();
        private final List<List<String>> toolNames = new ArrayList<>();
        private final List<String> toolResults = new ArrayList<>();

        @SafeVarargs
        private ScriptedModel(List<ContentBlock>... script) {
            this.script = Arrays.asList(script);
        }

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                int index = requests.size();
                requests.add(new ArrayList<>(messages));
                List<String> names = new ArrayList<>();
                if (tools != null) {
                    tools.forEach(tool -> names.add(tool.getName()));
                }
                toolNames.add(names);
                if (index > 0) {
                    collectLastToolResults(messages);
                }
                List<ContentBlock> content = index < script.size() ? script.get(index)
                        : Collections.<ContentBlock>singletonList(TextBlock.builder().text("完成").build());
                return Flux.just(ChatResponse.builder().content(content).build());
            });
        }

        private void collectLastToolResults(List<Msg> messages) {
            Msg last = messages.get(messages.size() - 1);
            if (last.getRole() != MsgRole.TOOL) {
                return;
            }
            for (ToolResultBlock result : last.getContentBlocks(ToolResultBlock.class)) {
                StringBuilder text = new StringBuilder();
                for (ContentBlock block : result.getOutput()) {
                    if (block instanceof TextBlock) {
                        text.append(((TextBlock) block).getText());
                    }
                }
                toolResults.add(text.toString());
            }
        }

        @Override
        public String getModelName() {
            return "scripted";
        }

    }

    /**
     * 回显工具：返回「工具名:次数」
     */
    private static class EchoTool implements AgentTool {

        private final String name;
        private final String description;
        private final AtomicInteger callCount = new AtomicInteger();

        private EchoTool(String name, String description) {
            this.name = name;
            this.description = description;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getDescription() {
            return description;
        }

        @Override
        public Map<String, Object> getParameters() {
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put("type", "object");
            parameters.put("properties", new LinkedHashMap<String, Object>());
            return parameters;
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.fromSupplier(() -> ToolResultBlock.text(name + ":" + callCount.incrementAndGet()));
        }

    }

}
