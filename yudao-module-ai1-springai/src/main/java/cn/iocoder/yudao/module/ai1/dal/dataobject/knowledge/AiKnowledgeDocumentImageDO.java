package cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 知识库-文档图片 DO：一图一行，文件本体走文件服务，这里只记稳定 URL
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_knowledge_document_image")
@KeySequence("ai1_knowledge_document_image_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeDocumentImageDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 知识库编号
     *
     * 关联 {@link AiKnowledgeDO#getId()}，服务端从所属文档写入
     */
    private Long knowledgeId;
    /**
     * 文档编号
     *
     * 关联 {@link AiKnowledgeDocumentDO#getId()}
     */
    private Long documentId;
    /**
     * 文档内展示顺序，从 1 开始
     */
    private Integer sort;
    /**
     * 来源页码，从 1 开始；PPTX 为幻灯片序号，无可靠分页的 DOCX 为空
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
     * 关联的图片派生检索分段编号
     *
     * 关联 {@link AiKnowledgeChunkDO#getId()}；未生成派生分段为空
     */
    private Long chunkId;
    /**
     * OCR 识别文本
     */
    private String ocrText;
    /**
     * 图片地址：文件服务返回的稳定地址；私有存储读取时按文档权限生成临时访问地址
     */
    private String url;

}
