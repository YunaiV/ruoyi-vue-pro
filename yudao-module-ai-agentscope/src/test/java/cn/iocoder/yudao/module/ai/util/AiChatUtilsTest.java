package cn.iocoder.yudao.module.ai.util;

import cn.iocoder.yudao.module.ai.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolChoice;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.model.transport.HttpTransportException;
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
    public void testApplyToolChoice() {
        List<ToolSchema> tools = ImmutableList.of(ToolSchema.builder().name("order_query").description("测试").build());
        GenerateOptions options = GenerateOptions.builder().temperature(0.7).build();

        // 自动、未配置、没有工具、指定的工具不在本次下发的工具里：不设置，返回原对象
        assertSame(options, AiChatUtils.applyToolChoice(options, tools, AiToolChoiceStrategyEnum.AUTO.getStrategy(), null));
        assertSame(options, AiChatUtils.applyToolChoice(options, tools, null, null));
        assertSame(options, AiChatUtils.applyToolChoice(options, Collections.emptyList(),
                AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null));
        assertSame(options, AiChatUtils.applyToolChoice(options, tools, AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "missing"));

        // 不使用、必须使用、指定工具：返回带 tool_choice 的新对象，其它参数保留，原对象不变
        GenerateOptions none = AiChatUtils.applyToolChoice(options, tools, AiToolChoiceStrategyEnum.NONE.getStrategy(), null);
        GenerateOptions required = AiChatUtils.applyToolChoice(options, tools, AiToolChoiceStrategyEnum.REQUIRED.getStrategy(), null);
        GenerateOptions specific = AiChatUtils.applyToolChoice(options, tools,
                AiToolChoiceStrategyEnum.SPECIFIC.getStrategy(), "order_query");
        assertInstanceOf(ToolChoice.None.class, none.getToolChoice());
        assertInstanceOf(ToolChoice.Required.class, required.getToolChoice());
        assertEquals("order_query", ((ToolChoice.Specific) specific.getToolChoice()).toolName());
        assertEquals(0.7, required.getTemperature());
        assertNull(options.getToolChoice());

        // 对话参数为空
        assertInstanceOf(ToolChoice.None.class, AiChatUtils.applyToolChoice(null, tools,
                AiToolChoiceStrategyEnum.NONE.getStrategy(), null).getToolChoice());
        assertNull(AiChatUtils.applyToolChoice(null, tools, null, null));
    }

    @Test
    public void testBuildGenerateOptions_alibaba() {
        // 开启思考：预算写 thinkingBudget，enable_thinking 追加到请求体
        GenerateOptions enabled = AiChatUtils.buildGenerateOptions(AiPlatformEnum.ALIBABA, "qwen-plus", 0.3, 1024,
                ImmutableMap.of(AiReasoningUtils.ALIBABA_ENABLE_THINKING, true, AiReasoningUtils.ALIBABA_THINKING_BUDGET, 2048), 0.8, 40);
        assertEquals("qwen-plus", enabled.getModelName());
        assertEquals(2048, enabled.getThinkingBudget());
        assertEquals(Boolean.TRUE, enabled.getAdditionalBodyParams().get(AiReasoningUtils.ALIBABA_ENABLE_THINKING));
        assertFalse(enabled.getAdditionalBodyParams().containsKey(AiReasoningUtils.ALIBABA_THINKING_BUDGET));
        assertEquals(40, enabled.getTopK());

        // 关闭思考：不写 thinkingBudget（扩展会在本地抛异常），预算原样追加到请求体
        GenerateOptions disabled = AiChatUtils.buildGenerateOptions(AiPlatformEnum.ALIBABA, "qwen-plus", 0.3, 1024,
                ImmutableMap.of(AiReasoningUtils.ALIBABA_ENABLE_THINKING, false, AiReasoningUtils.ALIBABA_THINKING_BUDGET, 512), null, null);
        assertNull(disabled.getThinkingBudget());
        assertEquals(Boolean.FALSE, disabled.getAdditionalBodyParams().get(AiReasoningUtils.ALIBABA_ENABLE_THINKING));
        assertEquals(512, disabled.getAdditionalBodyParams().get(AiReasoningUtils.ALIBABA_THINKING_BUDGET));
    }

    @Test
    public void testBuildGenerateOptions_anthropic() {
        // 已配置思考：thinking 整体追加到请求体，不传采样参数
        Map<String, Object> thinking = ImmutableMap.of(AiReasoningUtils.ANTHROPIC_THINKING_TYPE, AiReasoningUtils.ANTHROPIC_THINKING_ENABLED,
                AiReasoningUtils.ANTHROPIC_THINKING_BUDGET_TOKENS, 1024);
        GenerateOptions reasoning = AiChatUtils.buildGenerateOptions(AiPlatformEnum.ANTHROPIC, "claude-test", 0.7, 2048,
                ImmutableMap.of(AiReasoningUtils.ANTHROPIC_THINKING, thinking), 0.9, 40);
        assertEquals(thinking, reasoning.getAdditionalBodyParams().get(AiReasoningUtils.ANTHROPIC_THINKING));
        assertNull(reasoning.getThinkingBudget());
        assertNull(reasoning.getTemperature());
        assertNull(reasoning.getTopP());
        assertNull(reasoning.getTopK());
        assertEquals(2048, reasoning.getMaxTokens());

        // 未配置思考：采样参数照常写入，是否发送由模型工厂按 API 版本决定
        GenerateOptions plain = AiChatUtils.buildGenerateOptions(AiPlatformEnum.ANTHROPIC, "claude-test", 0.7, 2048, null, 0.9, 40);
        assertEquals(0.7, plain.getTemperature());
        assertEquals(0.9, plain.getTopP());
        assertEquals(40, plain.getTopK());
    }

    @Test
    public void testIsContextLengthExceeded_alibabaHttpError() {
        // 通义原生协议 HTTP 非 2xx：传输层异常只带响应体，按根节点 code 识别；限流、其它平台不算
        HttpTransportException exceeded = new HttpTransportException("HTTP request failed with status 400", 400,
                "{\"code\":\"context_length_exceeded\",\"message\":\"Input length exceeds the maximum context length\"}");
        HttpTransportException throttling = new HttpTransportException("HTTP request failed with status 429", 429,
                "{\"code\":\"Throttling.RateQuota\",\"message\":\"Requests rate limit exceeded\"}");
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, new RuntimeException(exceeded)));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, throttling));
        assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.OPENAI, exceeded));
    }

}
