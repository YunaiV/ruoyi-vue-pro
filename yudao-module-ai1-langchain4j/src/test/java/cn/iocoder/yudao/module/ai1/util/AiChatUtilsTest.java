package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.module.ai1.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ToolChoice;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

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
        // Ollama 没有 tool_choice：不使用时不下发工具定义；必须使用、指定工具时只下发工具定义
        List<ToolSpecification> tools = ImmutableList.of(ToolSpecification.builder().name("order_query").description("测试").build());
        ChatRequestParameters options = AiChatUtils.buildChatRequestParameters(AiPlatformEnum.OLLAMA, "qwen3", 0.7, 1024);
        assertSame(options, AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.NONE.getStrategy(), null));
        ChatRequestParameters required = AiChatUtils.applyTools(options, tools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        assertEquals(1, required.toolSpecifications().size());
        assertNull(required.toolChoice());
        ChatRequestParameters specific = AiChatUtils.applyTools(options, tools,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");
        assertEquals(1, specific.toolSpecifications().size());
        assertNull(specific.toolChoice());
    }

}
