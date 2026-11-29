package cn.iocoder.yudao.module.ai1.service.knowledge.index.bo;

import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * AI 知识库文档解析 Response BO
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeDocumentParseRespBO {

    /**
     * 纯文本正文，写入 ai1_knowledge_document.content
     */
    private String content;
    /**
     * Markdown 正文，写入 md_content；内置解析时与 content 相同或为空
     */
    private String mdContent;
    /**
     * 解析器返回的原始元数据，写入 processMetadata.engineMetadata
     */
    private Map<String, Object> engineMetadata;
    /**
     * 本次处理实际使用的配置快照，写入 processMetadata.parseSnapshot
     */
    private Map<String, Object> parseSnapshot;

    /**
     * 页数；无法得知时为空
     */
    private Integer pageCount;
    /**
     * 元素数（Docling 的 texts、tables、pictures 等）；无法得知时为空
     */
    private Integer elementCount;
    /**
     * 表格数；无法得知时为空
     */
    private Integer tableCount;

    /**
     * 解析出的图片（已按部署上限裁剪）
     */
    private List<Image> images = Collections.emptyList();
    /**
     * 实际下载到的原文件字节数；用于补全文档的 fileSize（例如远程链接导入时前端不知道大小）
     */
    private Long fileSize;

    // TODO DONE @AI：响应还是 RespBO 这种格式，看看要不要调整下；它是解析结果里的数据项，不是某个方法单独的响应，不叫 RespBO
    // TODO DONE @AI：内嵌要不要不要独立 BO？已改为解析结果的内嵌类，原 AiKnowledgeParsedImageBO 已删除
    /**
     * 解析出的图片
     *
     * {@link #bytes} 与 {@link #url} 二选一：内嵌图提取得到字节；Markdown 已有的外链图只记录地址（不归档）
     */
    @Data
    public static class Image {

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

}
