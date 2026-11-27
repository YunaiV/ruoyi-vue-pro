package cn.iocoder.yudao.module.ai.service.knowledge.index.bo;

import lombok.Data;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库图片派生分段 BO：每张图最多一条，由 kb-core 写入 IMAGE 来源的分段后调用 bindChunk 回写
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeImageChunkBO {

    /**
     * 图片编号
     */
    private Long imageId;
    /**
     * 分段内容：图号、图题、章节、图注与 OCR 文本去重拼接，长度已受限
     */
    private String content;

}
