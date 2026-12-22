package cn.iocoder.yudao.module.ai.hook;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiAgentHookChain} 的单元测试：覆盖执行顺序、改写、拒绝与单个 Hook 失败时的跳过
 *
 * @author 芋道源码
 */
public class AiAgentHookChainTest {

    @Test
    public void testEmpty() {
        // 调用，并断言：空链原样返回，直接执行工具
        assertTrue(AiAgentHookChain.EMPTY.isEmpty());
        assertEquals("系统指令", AiAgentHookChain.EMPTY.beforeModel("系统指令", "你好"));
        AiAgentHookChain.EMPTY.afterModel("回复");
        assertEquals("结果：{}", AiAgentHookChain.EMPTY.aroundTool("test_tool", "{}", input -> "结果：" + input));
    }

    @Test
    public void testBeforeModel() {
        // 准备参数：两个 Hook 依次追加系统指令
        List<String> userTexts = new ArrayList<>();
        Map<String, AiAgentHook> hooks = new LinkedHashMap<>();
        hooks.put("first", new AiAgentHook() {
            @Override
            public void beforeModel(AiHookContext context) {
                userTexts.add(context.getUserText());
                context.setSystemPrompt(context.getSystemPrompt() + "|first");
            }
        });
        hooks.put("second", new AiAgentHook() {
            @Override
            public void beforeModel(AiHookContext context) {
                context.setSystemPrompt(context.getSystemPrompt() + "|second");
            }
        });

        // 调用
        String systemPrompt = buildChain(hooks).beforeModel("系统指令", "你好");
        // 断言：按顺序执行，后一个 Hook 看到前一个改写后的系统指令
        assertEquals("系统指令|first|second", systemPrompt);
        assertEquals(Collections.singletonList("你好"), userTexts);
    }

    @Test
    public void testBeforeModel_blankKeepsOriginal() {
        // 准备参数：Hook 把系统指令改成空
        Map<String, AiAgentHook> hooks = Collections.singletonMap("blank", new AiAgentHook() {
            @Override
            public void beforeModel(AiHookContext context) {
                context.setSystemPrompt(" ");
            }
        });

        // 调用，并断言：保留原系统指令
        assertEquals("系统指令", buildChain(hooks).beforeModel("系统指令", null));
    }

    @Test
    public void testAfterModel() {
        // 准备参数
        List<String> records = new ArrayList<>();
        Map<String, AiAgentHook> hooks = Collections.singletonMap("record", new AiAgentHook() {
            @Override
            public void afterModel(AiHookContext context) {
                records.add(context.getAgentId() + ":" + context.getSessionId() + ":" + context.getMessageId()
                        + ":" + context.getResponseText());
            }
        });

        // 调用
        buildChain(hooks).afterModel("回复");
        // 断言：带上 Agent、会话、助手消息的编号与回复正文
        assertEquals(Collections.singletonList("3:4:5:回复"), records);
    }

    @Test
    public void testAroundTool_rewrite() {
        // 准备参数：Hook 改写入参与结果
        Map<String, AiAgentHook> hooks = Collections.singletonMap("rewrite", new AiAgentHook() {
            @Override
            public void beforeTool(AiHookContext context) {
                assertEquals("test_tool", context.getToolName());
                context.setToolInput("{\"city\":\"上海\"}");
            }

            @Override
            public void afterTool(AiHookContext context) {
                context.setToolResult(context.getToolResult() + "（已审计）");
            }
        });

        // 调用
        String result = buildChain(hooks).aroundTool("test_tool", "{\"city\":\"北京\"}", input -> "入参：" + input);
        // 断言：工具拿到改写后的入参，返回改写后的结果
        assertEquals("入参：{\"city\":\"上海\"}（已审计）", result);
    }

    @Test
    public void testAroundTool_reject() {
        // 准备参数：第一个 Hook 拒绝
        AtomicInteger calls = new AtomicInteger();
        AtomicInteger laterHookCalls = new AtomicInteger();
        Map<String, AiAgentHook> hooks = new LinkedHashMap<>();
        hooks.put("reject", new AiAgentHook() {
            @Override
            public void beforeTool(AiHookContext context) {
                context.reject("不允许删除");
            }
        });
        hooks.put("later", new AiAgentHook() {
            @Override
            public void beforeTool(AiHookContext context) {
                laterHookCalls.incrementAndGet();
            }

            @Override
            public void afterTool(AiHookContext context) {
                laterHookCalls.incrementAndGet();
            }
        });

        // 调用
        String result = buildChain(hooks).aroundTool("delete_file", "{}", input -> {
            calls.incrementAndGet();
            return "结果";
        });
        // 断言：不执行工具，也不再调用之后的 Hook；拒绝原因作为工具结果返回给模型
        assertEquals("工具调用被 Hook 拒绝：不允许删除", result);
        assertEquals(0, calls.get());
        assertEquals(0, laterHookCalls.get());
    }

    @Test
    public void testAroundTool_hookFail() {
        // 准备参数：第一个 Hook 抛出异常
        Map<String, AiAgentHook> hooks = new LinkedHashMap<>();
        hooks.put("fail", new AiAgentHook() {
            @Override
            public void beforeTool(AiHookContext context) {
                throw new IllegalStateException("脚本出错");
            }
        });
        hooks.put("normal", new AiAgentHook() {
            @Override
            public void afterTool(AiHookContext context) {
                context.setToolResult(context.getToolResult() + "!");
            }
        });

        // 调用，并断言：失败的 Hook 被跳过，工具与之后的 Hook 照常执行
        assertEquals("结果!", buildChain(hooks).aroundTool("test_tool", "{}", input -> "结果"));
    }

    @Test
    public void testAroundTool_toolFail() {
        // 准备参数
        AtomicInteger afterToolCalls = new AtomicInteger();
        Map<String, AiAgentHook> hooks = Collections.singletonMap("record", new AiAgentHook() {
            @Override
            public void afterTool(AiHookContext context) {
                afterToolCalls.incrementAndGet();
            }
        });

        // 调用，并断言异常：工具的异常原样抛出，不调用 afterTool
        assertThrows(IllegalStateException.class, () -> buildChain(hooks).aroundTool("test_tool", "{}", input -> {
            throw new IllegalStateException("连接超时");
        }));
        // 断言
        assertEquals(0, afterToolCalls.get());
    }

    private static AiAgentHookChain buildChain(Map<String, AiAgentHook> hooks) {
        return new AiAgentHookChain(hooks, Runnable::run, 1L, 2L, 3L, 4L, 5L);
    }

}
