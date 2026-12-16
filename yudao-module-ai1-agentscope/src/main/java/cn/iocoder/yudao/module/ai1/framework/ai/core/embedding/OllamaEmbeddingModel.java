package cn.iocoder.yudao.module.ai1.framework.ai.core.embedding;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ollama 的向量模型：POST {url}/api/embed，请求 model / input，响应 embeddings
 *
 * @author 芋道源码
 */
public class OllamaEmbeddingModel extends AbstractAiEmbeddingModel {

    private static final int BATCH_SIZE = 10;

    public OllamaEmbeddingModel(String url, Map<String, String> headers, String model) {
        super(null, url, headers, model, BATCH_SIZE);
    }

    @Override
    protected String buildEndpoint() {
        return StrUtil.removeSuffix(url, "/") + "/api/embed";
    }

    @Override
    protected Map<String, Object> buildBody(List<String> texts) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", texts);
        return body;
    }

    @Override
    protected List<float[]> parseVectors(JsonNode root, int size) {
        JsonNode embeddings = root.path("embeddings");
        if (!embeddings.isArray()) {
            return null;
        }
        List<float[]> vectors = new ArrayList<>(embeddings.size());
        for (JsonNode embedding : embeddings) {
            float[] vector = toVector(embedding);
            if (vector == null) {
                return null;
            }
            vectors.add(vector);
        }
        return vectors;
    }

}
