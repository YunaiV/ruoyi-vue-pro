package cn.iocoder.yudao.module.ai1.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.CosineSimilarity;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.RelevanceScore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 基于 LangChain4j 的向量库：{@link EmbeddingModel} 向量化 + {@link EmbeddingStore} 存储
 *
 * 对外的相似度分数、阈值统一用余弦相似度（与 Spring AI 制品一致）；LangChain4j 的相关性分数为 (余弦相似度 + 1) / 2，在这里换算
 *
 * @author 芋道源码
 */
public class LangChain4jVectorStore implements AiVectorStore {

    private final EmbeddingModel embeddingModel;
    private final EmbeddingStore<TextSegment> embeddingStore;

    public LangChain4jVectorStore(EmbeddingModel embeddingModel, EmbeddingStore<TextSegment> embeddingStore) {
        this.embeddingModel = embeddingModel;
        this.embeddingStore = embeddingStore;
    }

    @Override
    public void add(List<AiVectorDocument> documents) {
        if (CollUtil.isEmpty(documents)) {
            return;
        }
        List<TextSegment> segments = convertList(documents,
                document -> TextSegment.from(document.getText(), Metadata.from(document.getMetadata())));
        List<Embedding> embeddings = embeddingModel.embedAll(segments).content();
        embeddingStore.addAll(convertList(documents, AiVectorDocument::getId), embeddings, segments);
    }

    @Override
    public void delete(List<String> ids) {
        if (CollUtil.isNotEmpty(ids)) {
            embeddingStore.removeAll(ids);
        }
    }

    @Override
    public List<AiVectorDocument> similaritySearch(AiVectorSearchRequest request) {
        // 1. 检索：查询向量化，等值条件转成 Filter
        Filter filter = null;
        for (Map.Entry<String, Object> condition : request.getFilter().entrySet()) {
            Filter item = MetadataFilterBuilder.metadataKey(condition.getKey()).isEqualTo(String.valueOf(condition.getValue()));
            filter = filter == null ? item : filter.and(item);
        }
        List<EmbeddingMatch<TextSegment>> matches = embeddingStore.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(embeddingModel.embed(request.getQuery()).content())
                .maxResults(request.getTopK())
                .minScore(RelevanceScore.fromCosineSimilarity(request.getSimilarityThreshold()))
                .filter(filter).build()).matches();
        // 2. 转换结果：分数换算回余弦相似度
        List<AiVectorDocument> documents = new ArrayList<>(matches.size());
        for (EmbeddingMatch<TextSegment> match : matches) {
            TextSegment segment = match.embedded();
            documents.add(new AiVectorDocument(match.embeddingId(), segment != null ? segment.text() : null,
                    segment != null ? segment.metadata().toMap() : null, CosineSimilarity.fromRelevanceScore(match.score())));
        }
        return documents;
    }

}
