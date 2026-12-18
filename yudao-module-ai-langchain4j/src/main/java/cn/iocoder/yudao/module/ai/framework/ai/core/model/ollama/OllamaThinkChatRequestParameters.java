package cn.iocoder.yudao.module.ai.framework.ai.core.model.ollama;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.ollama.OllamaChatRequestParameters;

import java.util.List;
import java.util.Objects;

/**
 * Ollama 的请求参数：在 {@link OllamaChatRequestParameters} 之外携带 think 档位（low / medium / high）
 *
 * LangChain4j 的 {@link OllamaChatRequestParameters#think()} 只有布尔值，档位由本类随请求携带，
 * {@link OllamaThinkStreamingChatModel} 发送前取出，按档位路由到对应的客户端，再把 {@link #getDelegate()} 交给原生客户端
 *
 * 合并参数（如追加工具定义）后仍保留档位，避免同一会话里的后续请求丢失思考设置
 *
 * @author 芋道源码
 */
public class OllamaThinkChatRequestParameters implements ChatRequestParameters {

    /**
     * 原生的请求参数
     */
    private final OllamaChatRequestParameters delegate;
    /**
     * think 档位：low / medium / high，可为空
     */
    private final String thinkLevel;

    public OllamaThinkChatRequestParameters(OllamaChatRequestParameters delegate, String thinkLevel) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.thinkLevel = thinkLevel;
    }

    public OllamaChatRequestParameters getDelegate() {
        return delegate;
    }

    public String getThinkLevel() {
        return thinkLevel;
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
    public OllamaThinkChatRequestParameters overrideWith(ChatRequestParameters that) {
        // 覆盖方也携带档位时，以覆盖方为准
        if (that instanceof OllamaThinkChatRequestParameters) {
            OllamaThinkChatRequestParameters other = (OllamaThinkChatRequestParameters) that;
            return new OllamaThinkChatRequestParameters(delegate.overrideWith(other.delegate),
                    other.thinkLevel != null ? other.thinkLevel : thinkLevel);
        }
        return new OllamaThinkChatRequestParameters(delegate.overrideWith(that), thinkLevel);
    }

    @Override
    public OllamaThinkChatRequestParameters defaultedBy(ChatRequestParameters that) {
        return new OllamaThinkChatRequestParameters(delegate.defaultedBy(that), thinkLevel);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof OllamaThinkChatRequestParameters)) {
            return false;
        }
        OllamaThinkChatRequestParameters that = (OllamaThinkChatRequestParameters) o;
        return delegate.equals(that.delegate) && Objects.equals(thinkLevel, that.thinkLevel);
    }

    @Override
    public int hashCode() {
        return Objects.hash(delegate, thinkLevel);
    }

    @Override
    public String toString() {
        return "OllamaThinkChatRequestParameters{delegate=" + delegate + ", thinkLevel=" + thinkLevel + "}";
    }

}
