package cn.iocoder.yudao.module.ai1.service.knowledge.index.bo;

import lombok.Data;

/**
 * AI 知识库图片派生分段 Response BO：每张图最多一条，由文档索引 Service 写入 IMAGE 来源的分段后回写图片关联的分段
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeImageChunkRespBO {

    /**
     * 图片编号
     */
    private Long imageId;
    /**
     * 分段内容：图号、图题、章节、图注与 OCR 文本去重拼接，长度已受限
     */
    private String content;

}
