package cn.iocoder.yudao.module.ai1.service.knowledge;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeImageChunkRespBO;

import java.util.Collection;
import java.util.List;

/**
 * AI 知识库文档图片 Service
 *
 * @author 芋道源码
 */
public interface AiKnowledgeDocumentImageService {

    /**
     * 保存文档的图片：先删除该文档的旧图片记录，再按部署上限（image.max-count、image.max-bytes）裁剪后上传并入库
     *
     * 超出张数或大小的图片不保存（解析层已先裁剪并把跳过张数写入 parseSnapshot，这里再兜底一次）。
     * parseConfig.imageExtractEnabled 为 false 时只清理旧图，不保存。
     *
     * @param knowledge 知识库
     * @param document  文档
     * @param images    解析出的图片，可空
     * @return 入库的图片，按 sort 升序
     */
    List<AiKnowledgeDocumentImageDO> saveKnowledgeDocumentImageList(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document,
                                                                    List<AiKnowledgeDocumentParseRespBO.Image> images);

    /**
     * 构建图片派生分段内容：图号、图题、章节、图注；parseConfig.imageOcrEnabled 开启且配置了 ocr_model_id 时，
     * 调用 OCR 模型识别文字并写回 ocr_text（已有 ocr_text 的图片不重复识别）
     *
     * 单张图 OCR 失败只影响这一张（仅用图注），不抛异常；没有任何文字的图片不返回。
     *
     * @param knowledge 知识库
     * @param images    图片列表
     * @return 每张可检索的图片一条，content 长度受限
     */
    List<AiKnowledgeImageChunkRespBO> buildKnowledgeDocumentImageChunkList(AiKnowledgeDO knowledge, List<AiKnowledgeDocumentImageDO> images);

    /**
     * 绑定图片与其派生分段
     *
     * @param imageId 图片编号
     * @param chunkId 分段编号
     */
    void updateKnowledgeDocumentImageChunkId(Long imageId, Long chunkId);

    /**
     * 清空分段关联：派生分段被删除时调用，图片保留
     *
     * @param chunkIds 分段编号
     */
    void updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(Collection<Long> chunkIds);

    /**
     * 删除文档下全部图片记录
     *
     * @param documentId 文档编号
     */
    void deleteKnowledgeDocumentImageListByDocumentId(Long documentId);

    /**
     * 删除知识库下全部图片记录
     *
     * @param knowledgeId 知识库编号
     */
    void deleteKnowledgeDocumentImageListByKnowledgeId(Long knowledgeId);

    /**
     * 查询知识库文档图片
     *
     * @param id 编号
     * @return 图片
     */
    AiKnowledgeDocumentImageDO getKnowledgeDocumentImage(Long id);

    /**
     * 查询指定文档的图片列表，按 sort、id 升序
     *
     * @param documentId 文档编号
     * @return 图片列表
     */
    List<AiKnowledgeDocumentImageDO> getKnowledgeDocumentImageListByDocumentId(Long documentId);

    /**
     * 按分段编号查询图片列表（召回图证）
     *
     * @param chunkIds 分段编号
     * @return 图片列表
     */
    List<AiKnowledgeDocumentImageDO> getKnowledgeDocumentImageListByChunkIds(Collection<Long> chunkIds);

    /**
     * 查询指定文档的图片数量
     *
     * @param documentId 文档编号
     * @return 数量
     */
    int getKnowledgeDocumentImageCountByDocumentId(Long documentId);

}
