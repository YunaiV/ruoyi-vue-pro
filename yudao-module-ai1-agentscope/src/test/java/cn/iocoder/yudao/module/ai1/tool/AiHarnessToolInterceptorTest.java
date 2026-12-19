package cn.iocoder.yudao.module.ai1.tool;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolResultState;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.ToolInvocation;
import io.agentscope.core.tool.search.KeywordToolSearchStrategy;
import io.agentscope.core.tool.search.ToolSearchTool;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link AiHarnessToolInterceptor} 的单元测试：只放行本次装配的平台工具，未登记的原生工具、框架自行注册的工具一律拒绝
 *
 * @author 芋道源码
 */
public class AiHarnessToolInterceptorTest {

    @Test
    public void testIntercept_platformToolPassed() {
        // 准备参数
        AgentTool echo = new NamedTool("echo");
        AiHarnessToolInterceptor interceptor = buildInterceptor(echo);
        AtomicInteger executed = new AtomicInteger();

        // 调用
        ToolResultBlock result = interceptor.intercept(buildInvocation("echo", echo), countingNext(executed)).block();
        // 断言
        assertEquals(1, executed.get());
        assertEquals("ok", AiHarnessToolInterceptor.getText(result));
    }

    @Test
    public void testIntercept_unregisteredAgentToolDenied() {
        // 准备参数：框架自行注册、不是 ToolBase 的工具（如技能加载），不在平台工具里
        AiHarnessToolInterceptor interceptor = buildInterceptor(new NamedTool("echo"));
        AtomicInteger executed = new AtomicInteger();

        // 调用
        ToolResultBlock result = interceptor.intercept(buildInvocation("load_skill_through_path",
                new NamedTool("load_skill_through_path")), countingNext(executed)).block();
        // 断言：不执行，返回拒绝
        assertEquals(0, executed.get());
        assertEquals(ToolResultState.DENIED, result.getState());
        assertEquals(AiHarnessToolInterceptor.NOT_ALLOWED_RESULT, AiHarnessToolInterceptor.getText(result));
    }

    @Test
    public void testIntercept_nativeToolWithPlatformNameDenied() {
        // 准备参数：原生工具（ToolBase）与平台工具同名、但没有登记为原生工具
        AiHarnessToolInterceptor interceptor = buildInterceptor(new NamedTool(ToolSearchTool.NAME));
        AtomicInteger executed = new AtomicInteger();

        // 调用
        ToolResultBlock result = interceptor.intercept(buildInvocation(ToolSearchTool.NAME,
                new ToolSearchTool(new KeywordToolSearchStrategy())), countingNext(executed)).block();
        // 断言：不执行，返回拒绝
        assertEquals(0, executed.get());
        assertEquals(ToolResultState.DENIED, result.getState());
    }

    // ========== 测试数据 ==========

    private static AiHarnessToolInterceptor buildInterceptor(AgentTool... platformTools) {
        List<AgentTool> tools = Arrays.asList(platformTools);
        return new AiHarnessToolInterceptor(tools, Collections.<AiHarnessNativeTool>emptyList(), null,
                AiToolContext.builder().tenantId(1L).userId(100L).build(), 10);
    }

    private static ToolInvocation buildInvocation(String name, AgentTool tool) {
        return new ToolInvocation(name, tool, new LinkedHashMap<String, Object>(), RuntimeContext.empty(), "agent", "agent");
    }

    private static Function<ToolInvocation, Mono<ToolResultBlock>> countingNext(AtomicInteger executed) {
        return invocation -> Mono.fromSupplier(() -> {
            executed.incrementAndGet();
            return ToolResultBlock.text("ok");
        });
    }

    /**
     * 只有名称的工具：不是 ToolBase
     */
    private static class NamedTool implements AgentTool {

        private final String name;

        private NamedTool(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getDescription() {
            return name;
        }

        @Override
        public Map<String, Object> getParameters() {
            return Collections.<String, Object>singletonMap("type", "object");
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.just(ToolResultBlock.text("ok"));
        }

    }

}
