package cn.iocoder.yudao.module.ai1.framework.ai.core.vector;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 向量检索的请求
 *
 * @author 芋道源码
 */
public class AiVectorSearchRequest {

    /**
     * 查询文本
     */
    private final String query;
    /**
     * 返回的最大条数
     */
    private final int topK;
    /**
     * 相似度阈值，0 ~ 1；0 表示不过滤
     */
    private final double similarityThreshold;
    /**
     * 元数据的等值过滤条件，多个条件之间是「并且」
     */
    private final Map<String, Object> filter;

    private AiVectorSearchRequest(Builder builder) {
        this.query = builder.query;
        this.topK = builder.topK;
        this.similarityThreshold = builder.similarityThreshold;
        this.filter = Collections.unmodifiableMap(new LinkedHashMap<>(builder.filter));
    }

    public String getQuery() {
        return query;
    }

    public int getTopK() {
        return topK;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public Map<String, Object> getFilter() {
        return filter;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private String query = "";
        private int topK = 4;
        private double similarityThreshold = 0;
        private final Map<String, Object> filter = new LinkedHashMap<>();

        public Builder query(String query) {
            this.query = query;
            return this;
        }

        public Builder topK(int topK) {
            this.topK = topK;
            return this;
        }

        public Builder similarityThreshold(double similarityThreshold) {
            this.similarityThreshold = similarityThreshold;
            return this;
        }

        /**
         * 增加一个元数据的等值过滤条件
         */
        public Builder filterEquals(String key, Object value) {
            this.filter.put(key, value);
            return this;
        }

        public AiVectorSearchRequest build() {
            return new AiVectorSearchRequest(this);
        }

    }

}
