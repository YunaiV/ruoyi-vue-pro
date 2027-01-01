package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.CosineSimilarity;
import dev.langchain4j.store.embedding.RelevanceScore;
import dev.langchain4j.store.embedding.filter.Filter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 简单的 LangChain4j 向量存储：基于内存向量索引 {@link AiSimpleVectorIndex}，带 JSON 文件持久化
 *
 * 类路径里只有 langchain4j-core，没有官方的 InMemoryEmbeddingStore（在 langchain4j 主模块里），所以实现 {@link EmbeddingStore} 扩展点；
 * 外部向量库（Redis Stack、Qdrant、Milvus）由 yudao.ai.knowledge.vector-store 配置，见 {@link AiLazyEmbeddingStore}。
 * 注意：仅适合本地测试、小数据量使用
 *
 * @author 芋道源码
 */
public class AiSimpleEmbeddingStore implements EmbeddingStore<TextSegment> {

    private final AiSimpleVectorIndex index;

    public AiSimpleEmbeddingStore(AiSimpleVectorIndex index) {
        this.index = index;
    }

    @Override
    public String add(Embedding embedding) {
        String id = UUID.randomUUID().toString();
        add(id, embedding);
        return id;
    }

    @Override
    public void add(String id, Embedding embedding) {
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), null);
    }

    @Override
    public String add(Embedding embedding, TextSegment textSegment) {
        String id = UUID.randomUUID().toString();
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), Collections.singletonList(textSegment));
        return id;
    }

    @Override
    public List<String> addAll(List<Embedding> embeddings) {
        List<String> ids = generateIds(embeddings.size());
        addAll(ids, embeddings, null);
        return ids;
    }

    @Override
    public void addAll(List<String> ids, List<Embedding> embeddings, List<TextSegment> embedded) {
        List<AiSimpleVectorIndex.Entry> entries = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            TextSegment segment = embedded != null ? embedded.get(i) : null;
            AiSimpleVectorIndex.Entry entry = new AiSimpleVectorIndex.Entry();
            entry.setId(ids.get(i));
            entry.setVector(embeddings.get(i).vector());
            if (segment != null) {
                entry.setText(segment.text());
                entry.setMetadata(segment.metadata().toMap());
            }
            entries.add(entry);
        }
        index.put(entries);
    }

    @Override
    public void removeAll(Collection<String> ids) {
        index.remove(ids);
    }

    @Override
    public EmbeddingSearchResult<TextSegment> search(EmbeddingSearchRequest request) {
        // 过滤条件由 Filter 判定：先不带过滤、不限条数取出全部候选，再逐条判定
        Filter filter = request.filter();
        double threshold = CosineSimilarity.fromRelevanceScore(request.minScore());
        List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>();
        for (AiSimpleVectorIndex.Hit hit : index.search(request.queryEmbedding().vector(), Integer.MAX_VALUE, threshold, null)) {
            Metadata metadata = hit.getEntry().getMetadata() != null ? Metadata.from(hit.getEntry().getMetadata()) : new Metadata();
            if (filter != null && !filter.test(metadata)) {
                continue;
            }
            TextSegment segment = hit.getEntry().getText() != null ? TextSegment.from(hit.getEntry().getText(), metadata) : null;
            matches.add(new EmbeddingMatch<>(RelevanceScore.fromCosineSimilarity(hit.getScore()), hit.getEntry().getId(),
                    Embedding.from(hit.getEntry().getVector()), segment));
            if (matches.size() >= request.maxResults()) {
                break;
            }
        }
        return new EmbeddingSearchResult<>(matches);
    }

}
