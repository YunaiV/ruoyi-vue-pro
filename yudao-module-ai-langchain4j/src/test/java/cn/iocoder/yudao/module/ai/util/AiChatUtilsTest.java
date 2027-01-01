package cn.iocoder.yudao.module.ai.util;

import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama.OllamaThinkChatRequestParameters;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiChatUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiChatUtilsTest {

    @Test
    public void testApplyTools() {
        List<ToolSpecification> tools = ImmutableList.of(ToolSpecification.builder().name("order_query").description("测试").build(),
                ToolSpecification.builder().name("todo_write").description("测试").build());
        ChatRequestParameters options = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OPENAI, "gpt-4o", 0.7, 1024);

        // 没有工具：返回原对象
        assertSame(options, AiChatUtils.applyTools(options, Collections.emptyList(),
                AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
        // 自动、未配置：只下发工具定义
        ChatRequestParameters auto = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.AUTO.getStrategy(), null);
        assertEquals(2, auto.toolSpecifications().size());
        assertNull(auto.toolChoice());
        assertNull(AiChatUtils.applyTools(options, tools, null, null).toolChoice());
        // 不使用：带着工具定义发送 none
        ChatRequestParameters none = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.NONE.getStrategy(), null);
        assertEquals(2, none.toolSpecifications().size());
        assertEquals(ToolChoice.NONE, none.toolChoice());
        // 必须使用：其它参数保留
        ChatRequestParameters required = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        assertEquals(2, required.toolSpecifications().size());
        assertEquals(ToolChoice.REQUIRED, required.toolChoice());
        assertEquals("gpt-4o", required.modelName());
        // 指定工具：只下发这一个工具并要求调用；指定的工具不在本次的工具里时按自动
        ChatRequestParameters specific = AiChatUtils.applyTools(options, tools,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");
        assertEquals(1, specific.toolSpecifications().size());
        assertEquals("order_query", specific.toolSpecifications().get(0).name());
        assertEquals(ToolChoice.REQUIRED, specific.toolChoice());
        ChatRequestParameters missing = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "missing");
        assertEquals(2, missing.toolSpecifications().size());
        assertNull(missing.toolChoice());
    }

    @Test
    public void testApplyTools_ollama() {
        // Ollama 没有 tool_choice：不使用时不下发工具定义；必须使用时下发全部工具定义；指定工具时只下发该工具，目标不可用时按自动
        List<ToolSpecification> tools = ImmutableList.of(ToolSpecification.builder().name("order_query").description("测试").build(),
                ToolSpecification.builder().name("weather").description("测试").build());
        ChatRequestParameters options = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OLLAMA, "qwen3", 0.7, 1024);
        assertSame(options, AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.NONE.getStrategy(), null));
        ChatRequestParameters required = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        assertEquals(2, required.toolSpecifications().size());
        assertNull(required.toolChoice());
        ChatRequestParameters specific = AiChatUtils.applyTools(options, tools,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");
        assertEquals(1, specific.toolSpecifications().size());
        assertEquals("order_query", specific.toolSpecifications().get(0).name());
        assertNull(specific.toolChoice());
        ChatRequestParameters missing = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "missing");
        assertEquals(2, missing.toolSpecifications().size());
        assertNull(missing.toolChoice());
    }

    @Test
    public void testBuildChatRequestParameters_ollamaThink() {
        // 调用：档位、布尔值、未配置思考
        ChatRequestParameters high = buildOllamaParameters(Collections.<String, Object>singletonMap(
                AiReasoningUtils.OLLAMA_THINK, "high"));
        ChatRequestParameters disabled = buildOllamaParameters(Collections.<String, Object>singletonMap(
                AiReasoningUtils.OLLAMA_THINK, false));
        ChatRequestParameters unset = buildOllamaParameters(null);
        // 断言：档位随请求携带，原生参数按开启处理；其它参数照常
        OllamaThinkChatRequestParameters level = assertInstanceOf(OllamaThinkChatRequestParameters.class, high);
        assertEquals("high", level.getThinkLevel());
        assertTrue(level.getDelegate().think());
        assertEquals("gpt-oss", level.modelName());
        assertEquals(0.7, level.temperature().doubleValue(), 1e-9);
        assertEquals(Integer.valueOf(1024), level.maxOutputTokens());
        // 断言：布尔值、未配置思考仍是原生参数，行为不变
        assertFalse(assertInstanceOf(OllamaChatRequestParameters.class, disabled).think());
        assertNull(assertInstanceOf(OllamaChatRequestParameters.class, unset).think());
    }

    @Test
    public void testApplyTools_ollamaThinkLevel() {
        // 准备参数：带档位的 Ollama 参数
        List<ToolSpecification> tools = ImmutableList.of(ToolSpecification.builder().name("order_query").description("测试").build());
        ChatRequestParameters options = buildOllamaParameters(Collections.<String, Object>singletonMap(
                AiReasoningUtils.OLLAMA_THINK, "low"));

        // 调用，并断言：按 Ollama 处理（没有 tool_choice），合并工具定义后仍保留档位
        assertSame(options, AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.NONE.getStrategy(), null));
        ChatRequestParameters required = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        assertNull(required.toolChoice());
        assertEquals(1, required.toolSpecifications().size());
        assertEquals("low", assertInstanceOf(OllamaThinkChatRequestParameters.class, required).getThinkLevel());
    }

    private static ChatRequestParameters buildOllamaParameters(Map<String, Object> reasoningOptions) {
        return AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OLLAMA, "gpt-oss", 0.7, 1024, reasoningOptions, null, null);
    }

}
