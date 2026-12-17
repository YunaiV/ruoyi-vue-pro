package cn.iocoder.yudao.module.ai1.service.knowledge.index.parse;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * AI 知识库解析结果的短期缓存：导入预览、分段预览、提交导入、异步处理对同一文件只解析一次
 *
 * 缓存按（租户、知识库、URL、解析配置）区分；图片总字节数过大的结果不缓存，避免占用内存。
 * 不依赖其它 Bean：实际解析由调用方（文档索引 Service）以 loader 传入，避免与文档处理循环依赖
 *
 * @author 芋道源码
 */
@Component
public class AiKnowledgeParseCache {

    /**
     * 缓存的图片总字节数上限
     */
    private static final long MAX_IMAGE_BYTES = 20L * 1024 * 1024;

    private final Cache<String, AiKnowledgeDocumentParseRespBO> cache = CacheBuilder.newBuilder()
            .maximumSize(20).expireAfterWrite(10, TimeUnit.MINUTES).build();

    /**
     * 解析文档
     *
     * @param knowledge 知识库
     * @param document  文档（至少含 url、name）
     * @param useCache  是否使用缓存；重新解析时传 false，并刷新缓存
     * @param loader    未命中缓存时的实际解析
     * @return 解析结果
     */
    public AiKnowledgeDocumentParseRespBO parse(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document, boolean useCache,
                                          Supplier<AiKnowledgeDocumentParseRespBO> loader) {
        // 1. 使用缓存时先查缓存；重新解析时先失效旧的缓存
        String key = buildKey(knowledge, document);
        if (useCache) {
            AiKnowledgeDocumentParseRespBO cached = cache.getIfPresent(key);
            if (cached != null) {
                return cached;
            }
        } else {
            cache.invalidate(key);
        }
        // 2. 实际解析，图片总字节数不超过上限时才缓存
        AiKnowledgeDocumentParseRespBO result = loader.get();
        if (result != null && getImageBytes(result) <= MAX_IMAGE_BYTES) {
            cache.put(key, result);
        }
        return result;
    }

    /**
     * 计算解析结果中图片的总字节数
     *
     * @param result 解析结果
     * @return 总字节数；只有远程地址、没有内容的图片不计
     */
    private static long getImageBytes(AiKnowledgeDocumentParseRespBO result) {
        if (CollUtil.isEmpty(result.getImages())) {
            return 0;
        }
        long total = 0;
        for (AiKnowledgeDocumentParseRespBO.Image image : result.getImages()) {
            total += image.getBytes() != null ? image.getBytes().length : 0;
        }
        return total;
    }

    /**
     * 构建缓存键：租户、知识库、文件（地址、名字、类型）与解析配置（解析参数、OCR 模型）任一不同都重新解析
     *
     * @param knowledge 知识库
     * @param document  文档
     * @return 缓存键
     */
    private static String buildKey(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document) {
        return TenantContextHolder.getTenantId() + "|" + knowledge.getId() + "|" + document.getUrl() + "|"
                + document.getName() + "|" + document.getFileType() + "|"
                + JsonUtils.toJsonString(knowledge.getParseConfig()) + "|" + knowledge.getOcrModelId();
    }

}
