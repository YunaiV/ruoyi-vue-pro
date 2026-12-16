package cn.iocoder.yudao.module.ai1.framework.ai.core.embedding;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议的向量模型：POST {baseUrl}/embeddings，请求 model / input，响应 data[].index / data[].embedding
 *
 * OpenAI、阿里云百炼（兼容模式）以及其它兼容平台都是这个结构
 *
 * @author 芋道源码
 */
public class OpenAiCompatibleEmbeddingModel extends AbstractAiEmbeddingModel {

    /**
     * 单次请求的最大文本数：阿里云百炼的 text-embedding-v3 / v4 最多 10 条，统一按 10 条分批
     */
    private static final int BATCH_SIZE = 10;

    /**
     * @param baseUrl 接口地址，含 /v1，例如 https://api.openai.com/v1
     */
    public OpenAiCompatibleEmbeddingModel(String apiKey, String baseUrl, Map<String, String> headers, String model) {
        super(apiKey, baseUrl, headers, model, BATCH_SIZE);
    }

    @Override
    protected String buildEndpoint() {
        return StrUtil.removeSuffix(url, "/") + "/embeddings";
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
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            return null;
        }
        // 按 index 放回对应位置：协议不保证返回顺序
        float[][] vectors = new float[size][];
        int position = 0;
        for (JsonNode item : data) {
            int index = item.path("index").asInt(position);
            if (index >= 0 && index < size) {
                vectors[index] = toVector(item.path("embedding"));
            }
            position++;
        }
        for (float[] vector : vectors) {
            if (vector == null) {
                return null;
            }
        }
        return Arrays.asList(vectors);
    }

}
