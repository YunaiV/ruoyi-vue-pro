package cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 知识库-文档分段 DO
 *
 * @author xiaoxin
 */
@TableName(value = "ai1_knowledge_chunk")
@KeySequence("ai1_knowledge_chunk_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeChunkDO extends TenantBaseDO {

    /**
     * 向量库的编号 - 空值
     */
    public static final String VECTOR_ID_EMPTY = "";

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 知识库编号
     * <p>
     * 关联 {@link AiKnowledgeDO#getId()}
     */
    private Long knowledgeId;
    /**
     * 文档编号
     * <p>
     * 关联 {@link AiKnowledgeDocumentDO#getId()}
     */
    private Long documentId;
    /**
     * 分段内容
     */
    private String content;
    /**
     * 分段内容长度
     */
    private Integer contentLength;

    /**
     * 向量库的编号
     */
    private String vectorId;
    /**
     * token 数量
     */
    private Integer tokens;

    /**
     * 召回次数
     */
    private Integer retrievalCount;

    /**
     * 状态
     * <p>
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

    /**
     * 文档内排序，从 1 开始；图片派生分段追加在正文之后
     */
    private Integer sort;
    /**
     * 原文段落序号，从 0 开始；解析器不能可靠提供位置时为空
     */
    private Integer paragraphIndex;
    /**
     * 参与索引文本的 SHA-256
     */
    private String contentHash;
    /**
     * 来源
     * <p>
     * 枚举 {@link AiKnowledgeChunkSourceEnum}
     */
    private Integer source;

}
