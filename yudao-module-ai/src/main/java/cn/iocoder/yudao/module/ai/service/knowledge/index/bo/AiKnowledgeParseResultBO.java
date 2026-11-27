package cn.iocoder.yudao.module.ai.service.knowledge.index.bo;

import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Map;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库文档解析结果 BO
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeParseResultBO {

    /**
     * 纯文本正文，写入 ai_knowledge_document.content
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
    private List<AiKnowledgeParsedImageBO> images = Collections.emptyList();
    /**
     * 实际下载到的原文件字节数；用于补全文档的 fileSize（例如远程链接导入时前端不知道大小）
     */
    private Long fileSize;

}
