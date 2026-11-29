package cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDocumentSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeProcessStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Map;

/**
 * AI 知识库-文档 DO
 *
 * 检索、解析、去重配置在知识库上（{@link AiKnowledgeDO#getSearchConfig()}、{@link AiKnowledgeDO#getParseConfig()}、
 * {@link AiKnowledgeDO#getDedupConfig()}）；文档只保存分段规则的平铺字段，以及实际处理时的快照（{@link Metadata}）
 *
 * @author xiaoxin
 */
@TableName(value = "ai1_knowledge_document", autoResultMap = true)
@KeySequence("ai1_knowledge_document_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeDocumentDO extends BaseDO {

    // ========== 基本信息 ==========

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
     * 文档名称
     */
    private String name;
    /**
     * 文件 URL
     */
    private String url;
    /**
     * 内容（解析后的纯文本，用于分段）
     */
    private String content;
    /**
     * 文档长度
     */
    private Integer contentLength;
    /**
     * 文档 token 数量
     */
    private Integer tokens;
    /**
     * 召回次数
     */
    private Integer retrievalCount;
    /**
     * 覆盖导入：待替换的旧文档编号
     *
     * 关联 {@link AiKnowledgeDocumentDO#getId()}；新文档处理成功、且旧文档删除成功后清空，删除失败保留以便再次处理时重试
     */
    private Long replaceDocumentId;

    // ========== 处理状态 ==========

    /**
     * 处理状态
     * <p>
     * 枚举 {@link AiKnowledgeProcessStatusEnum}；只有处理完成的文档参与召回
     */
    private Integer processStatus;
    /**
     * 最近一次失败的可展示消息，重试开始或成功时清空
     */
    private String processErrorMessage;
    /**
     * 最近一次主流程耗时，单位毫秒
     */
    private Long processDuration;
    /**
     * 文档处理信息：本次实际使用的解析配置、解析引擎返回的信息、自动分段实际选用的切分器
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ProcessMetadata processMetadata;
    /**
     * 当前文档未删除的分段总数（含停用分段）
     */
    private Integer chunkCount;

    // ========== 分段规则 ==========

    /**
     * 分段方式
     * <p>
     * 枚举 {@link AiKnowledgeChunkStrategyEnum}
     */
    private Integer chunkStrategy;
    /**
     * 分段最大 Token 数
     */
    private Integer chunkMaxTokens;
    /**
     * 分段重叠 Token 数；为空按切分器默认值，处理后回写实际生效值
     */
    private Integer chunkOverlapTokens;
    /**
     * 分隔符：单个字面量，{@link AiKnowledgeChunkStrategyEnum#DELIMITER} 时必填
     */
    private String delimiter;
    /**
     * 正则：{@link AiKnowledgeChunkStrategyEnum#REGEX} 时必填
     */
    private String chunkRegex;
    /**
     * 智能分段使用的对话模型编号：{@link AiKnowledgeChunkStrategyEnum#SMART} 时必填
     */
    private Long chunkModelId;

    // ========== 文件与解析信息 ==========

    /**
     * 文件格式，例如 pdf、docx
     */
    private String fileType;
    /**
     * 原文件字节数
     */
    private Long fileSize;
    /**
     * 导入方式
     * <p>
     * 枚举 {@link AiKnowledgeDocumentSourceEnum}
     */
    private Integer source;
    /**
     * 解析文本的 SHA-256
     */
    private String contentHash;
    /**
     * 总页数
     */
    private Integer pageCount;
    /**
     * 结构元素数量
     */
    private Integer elementCount;
    /**
     * 表格数量
     */
    private Integer tableCount;
    /**
     * 入库图片数
     */
    private Integer imageCount;
    /**
     * 结构化解析产出的 Markdown
     */
    private String mdContent;

    /**
     * 文档处理信息
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProcessMetadata {

        /**
         * 本次处理实际使用的解析配置快照：engine、ocrEnabled、tableStructureEnabled、imageExtractEnabled、
         * imageOcrEnabled、ocrModelId 等
         */
        private Map<String, Object> parseSnapshot;
        /**
         * 解析器返回的元数据，原样存放
         */
        private Map<String, Object> engineMetadata;
        /**
         * 自动分段实际选用的切分器，取自 AiDocumentSplitStrategyEnum 的 code；其它分段方式为空
         */
        private String splitter;

    }

}
