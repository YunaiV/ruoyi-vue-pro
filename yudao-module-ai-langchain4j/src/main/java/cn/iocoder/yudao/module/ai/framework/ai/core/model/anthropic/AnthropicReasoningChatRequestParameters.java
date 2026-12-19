package cn.iocoder.yudao.module.ai.framework.ai.core.model.anthropic;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.anthropic.AnthropicChatRequestParameters;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ToolChoice;

import java.util.List;
import java.util.Objects;

/**
 * Anthropic 的请求参数：在 {@link AnthropicChatRequestParameters} 之外携带 thinking.display、output_config.effort
 *
 * LangChain4j 的请求级参数只有 thinkingType、thinkingBudgetTokens，display 与 effort 只能在构建客户端时指定，
 * 所以由本类随请求携带，{@link AnthropicReasoningStreamingChatModel} 发送前取出，按它们路由到对应的客户端，
 * 再把 {@link #getDelegate()} 交给原生客户端
 *
 * 合并参数（如追加工具定义）后仍保留这两个值，避免同一会话里的后续请求丢失思考设置
 *
 * @author 芋道源码
 */
public class AnthropicReasoningChatRequestParameters implements ChatRequestParameters {

    /**
     * 原生的请求参数
     */
    private final AnthropicChatRequestParameters delegate;
    /**
     * thinking.display，可为空
     */
    private final String thinkingDisplay;
    /**
     * output_config.effort，可为空
     */
    private final String effort;

    public AnthropicReasoningChatRequestParameters(AnthropicChatRequestParameters delegate, String thinkingDisplay,
                                                   String effort) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.thinkingDisplay = thinkingDisplay;
        this.effort = effort;
    }

    public AnthropicChatRequestParameters getDelegate() {
        return delegate;
    }

    public String getThinkingDisplay() {
        return thinkingDisplay;
    }

    public String getEffort() {
        return effort;
    }

    @Override
    public String modelName() {
        return delegate.modelName();
    }

    @Override
    public Double temperature() {
        return delegate.temperature();
    }

    @Override
    public Double topP() {
        return delegate.topP();
    }

    @Override
    public Integer topK() {
        return delegate.topK();
    }

    @Override
    public Double frequencyPenalty() {
        return delegate.frequencyPenalty();
    }

    @Override
    public Double presencePenalty() {
        return delegate.presencePenalty();
    }

    @Override
    public Integer maxOutputTokens() {
        return delegate.maxOutputTokens();
    }

    @Override
    public List<String> stopSequences() {
        return delegate.stopSequences();
    }

    @Override
    public List<ToolSpecification> toolSpecifications() {
        return delegate.toolSpecifications();
    }

    @Override
    public ToolChoice toolChoice() {
        return delegate.toolChoice();
    }

    @Override
    public ResponseFormat responseFormat() {
        return delegate.responseFormat();
    }

    @Override
    public AnthropicReasoningChatRequestParameters overrideWith(ChatRequestParameters that) {
        // 覆盖方也携带 display、effort 时，以覆盖方为准
        if (that instanceof AnthropicReasoningChatRequestParameters) {
            AnthropicReasoningChatRequestParameters other = (AnthropicReasoningChatRequestParameters) that;
            return new AnthropicReasoningChatRequestParameters(delegate.overrideWith(other.delegate),
                    other.thinkingDisplay != null ? other.thinkingDisplay : thinkingDisplay,
                    other.effort != null ? other.effort : effort);
        }
        return new AnthropicReasoningChatRequestParameters(delegate.overrideWith(that), thinkingDisplay, effort);
    }

    @Override
    public AnthropicReasoningChatRequestParameters defaultedBy(ChatRequestParameters that) {
        return new AnthropicReasoningChatRequestParameters(delegate.defaultedBy(that), thinkingDisplay, effort);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AnthropicReasoningChatRequestParameters)) {
            return false;
        }
        AnthropicReasoningChatRequestParameters that = (AnthropicReasoningChatRequestParameters) o;
        return delegate.equals(that.delegate) && Objects.equals(thinkingDisplay, that.thinkingDisplay)
                && Objects.equals(effort, that.effort);
    }

    @Override
    public int hashCode() {
        return Objects.hash(delegate, thinkingDisplay, effort);
    }

    @Override
    public String toString() {
        return "AnthropicReasoningChatRequestParameters{delegate=" + delegate + ", thinkingDisplay=" + thinkingDisplay
                + ", effort=" + effort + "}";
    }

}
