package cn.iocoder.yudao.module.ai.service.knowledge.index.bo;

import lombok.Data;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库文档解析出的图片 BO
 *
 * {@link #bytes} 与 {@link #url} 二选一：内嵌图提取得到字节；Markdown 已有的外链图只记录地址（不归档）
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeParsedImageBO {

    /**
     * 图片内容
     */
    private byte[] bytes;
    /**
     * 图片地址：没有字节时使用（例如 Markdown 中已有的外链图片）
     */
    private String url;
    /**
     * MIME 类型，例如 image/png
     */
    private String mimeType;

    /**
     * 来源页码，从 1 开始；PPTX 为幻灯片序号；无可靠分页时为空
     */
    private Integer pageNo;
    /**
     * 完整图注，例如「图 5 合格证列表」
     */
    private String caption;
    /**
     * 图号，例如「图 5」「Figure 2-1」
     */
    private String figureNo;
    /**
     * 图题，例如「合格证列表」
     */
    private String figureTitle;
    /**
     * 所属章节标题
     */
    private String sectionTitle;
    /**
     * 文档内顺序，从 1 开始；为空时按列表顺序
     */
    private Integer sort;

}
