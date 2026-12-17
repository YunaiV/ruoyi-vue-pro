package cn.iocoder.yudao.module.ai1.framework.ai.core.vector;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 向量库的文档：一段文本及其元数据；检索返回时带相似度分数
 *
 * 知识库的分段、重排的候选都用它表示，不依赖 AI 框架
 *
 * @author 芋道源码
 */
public class AiVectorDocument {

    /**
     * 文档编号：向量库里的主键
     */
    private final String id;
    /**
     * 文本
     */
    private final String text;
    /**
     * 元数据
     */
    private final Map<String, Object> metadata;
    /**
     * 相似度分数，0 ~ 1；只有检索返回的文档才有
     */
    private final Double score;

    public AiVectorDocument(String text) {
        this(null, text, null, null);
    }

    public AiVectorDocument(String id, String text, Map<String, Object> metadata, Double score) {
        this.id = id;
        this.text = text;
        this.metadata = metadata != null ? new HashMap<>(metadata) : new HashMap<>();
        this.score = score;
    }

    public String getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public Map<String, Object> getMetadata() {
        return Collections.unmodifiableMap(metadata);
    }

    public Double getScore() {
        return score;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private String id;
        private String text;
        private Map<String, Object> metadata;
        private Double score;

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder text(String text) {
            this.text = text;
            return this;
        }

        public Builder metadata(Map<String, Object> metadata) {
            this.metadata = metadata;
            return this;
        }

        public Builder score(Double score) {
            this.score = score;
            return this;
        }

        public AiVectorDocument build() {
            return new AiVectorDocument(id, text, metadata, score);
        }

    }

}
