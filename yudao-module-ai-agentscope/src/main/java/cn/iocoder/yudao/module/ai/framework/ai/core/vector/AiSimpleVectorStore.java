package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AiEmbeddingModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 简单的向量库：向量模型 + 向量索引 {@link AiVectorIndex}
 *
 * 索引默认为本地内存索引 {@link AiSimpleVectorIndex}（仅适合本地测试、小数据量），也可以是 Redis Stack、Qdrant、Milvus 等外部向量库
 *
 * @author 芋道源码
 */
public class AiSimpleVectorStore implements AiVectorStore {

    private final AiEmbeddingModel embeddingModel;
    private final AiVectorIndex index;

    public AiSimpleVectorStore(AiEmbeddingModel embeddingModel, AiVectorIndex index) {
        this.embeddingModel = embeddingModel;
        this.index = index;
    }

    @Override
    public void add(List<AiVectorDocument> documents) {
        if (CollUtil.isEmpty(documents)) {
            return;
        }
        List<float[]> vectors = embeddingModel.embed(convertList(documents, AiVectorDocument::getText));
        List<AiSimpleVectorIndex.Entry> entries = new ArrayList<>(documents.size());
        for (int i = 0; i < documents.size(); i++) {
            AiVectorDocument document = documents.get(i);
            entries.add(new AiSimpleVectorIndex.Entry().setId(document.getId()).setText(document.getText())
                    .setMetadata(document.getMetadata()).setVector(vectors.get(i)));
        }
        index.put(entries);
    }

    @Override
    public void delete(List<String> ids) {
        if (CollUtil.isNotEmpty(ids)) {
            index.remove(ids);
        }
    }

    @Override
    public List<AiVectorDocument> similaritySearch(AiVectorSearchRequest request) {
        float[] query = embeddingModel.embed(Collections.singletonList(request.getQuery())).get(0);
        return convertList(index.search(query, request.getTopK(), request.getSimilarityThreshold(), request.getFilter()),
                hit -> new AiVectorDocument(hit.getEntry().getId(), hit.getEntry().getText(),
                        hit.getEntry().getMetadata(), hit.getScore()));
    }

}
