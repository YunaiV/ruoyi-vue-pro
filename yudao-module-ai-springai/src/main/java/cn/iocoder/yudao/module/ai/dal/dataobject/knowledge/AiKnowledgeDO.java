package cn.iocoder.yudao.module.ai.dal.dataobject.knowledge;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeSearchIndexStatusEnum;
import cn.iocoder.yudao.module.ai.util.AiKnowledgeUtils;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;

// TODO DONE @AI：字段要分块么？和界面可以对齐那种感觉？（按 KnowledgeForm 的「基本信息 / 检索 / 解析」三个 Tab 分块，另加归属与公开；字段名、映射不变）

/**
 * AI 知识库 DO
 *
 * @author xiaoxin
 */
@TableName(value = "ai_knowledge", autoResultMap = true)
@KeySequence("ai_knowledge_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
public class AiKnowledgeDO extends TenantBaseDO {

    // ========== 基本信息 ==========

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 知识库名称
     */
    private String name;
    /**
     * 知识库描述
     */
    private String description;
    /**
     * 头像
     */
    private String avatar;
    /**
     * 状态
     * <p>
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 上传去重配置；为空按默认值处理
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private DedupConfig dedupConfig;

    // ========== 归属与公开 ==========

    // TODO DONE @AI：“；创建时取登录用户。历史数据可能为 0，不匹配任何用户，只在控制台可见”数据修复掉。其它模块也是噢。
    //  本地库核对（含逻辑删除）无 user_id 为空或 <= 0 的记录，无需数据修复；已删除下方过时说明。
    /**
     * 创建用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}；创建时取登录用户
     */
    private Long userId;
    /**
     * 是否公开到广场
     *
     * 公开后同租户用户可在 Agent 中绑定；仅管理员可上架、下架
     */
    private Boolean publicStatus;

    // ========== 检索 ==========

    /**
     * 检索模式
     * <p>
     * 枚举 {@link AiKnowledgeRetrievalModeEnum}
     */
    private String retrievalMode;
    /**
     * 向量模型编号
     *
     * 关联 {@link AiModelDO#getId()}
     */
    private Long embeddingModelId;
    /**
     * 重排模型编号，为空表示不重排
     *
     * 关联 {@link AiModelDO#getId()}
     */
    private Long rerankModelId;
    /**
     * 重排模型标识
     *
     * 冗余 {@link AiModelDO#getModel()}
     */
    private String rerankModel;
    /**
     * 检索配置
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private SearchConfig searchConfig;
    /**
     * 全文索引状态
     * <p>
     * 枚举 {@link AiKnowledgeSearchIndexStatusEnum}，由系统任务维护
     */
    private Integer searchIndexStatus;

    // ========== 解析 ==========

    /**
     * 解析配置；为空表示内置解析加默认选项
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ParseConfig parseConfig;
    /**
     * 图片文字识别（OCR）模型编号，是否调用看 {@link ParseConfig#getImageOcrEnabled()}
     *
     * 关联 {@link AiModelDO#getId()}
     */
    private Long ocrModelId;

    /**
     * 检索配置：覆盖整条搜索链路的调参；召回测试请求中使用同一类型，字段全部可空，逐字段回落到库配置
     *
     * 缺省值见 {@link AiKnowledgeUtils#fillSearchConfig(SearchConfig)}
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchConfig {

        /**
         * 返回条数
         */
        private Integer topK;
        /**
         * 相似度阈值，0 表示不过滤；只过滤向量路相似度
         */
        private Double similarityThreshold;
        /**
         * 邻近分段数：命中分段前后各取 N 段，范围 0-3，0 为不扩展
         */
        private Integer neighborChunkCount;
        /**
         * 每路召回候选上限；为空由 Top K 推导，不得小于 Top K
         */
        private Integer recallCandidateCount;
        /**
         * 融合策略，枚举 {@link AiKnowledgeFusionStrategyEnum}，空值按 RRF
         */
        private Integer fusionStrategy;
        /**
         * RRF 平滑常数，范围 1-200，缺省 60
         */
        private Integer rrfK;
        /**
         * 向量权重（加权融合），范围 0-1，缺省 0.5；全文权重 = 1 - 向量权重
         */
        private Double denseWeight;
        /**
         * 送入重排的候选数；为空使用检索默认值，不小于 Top K
         */
        private Integer rerankCandidateCount;

    }

    /**
     * 解析配置
     *
     * 缺省值见 {@link AiKnowledgeUtils#fillParseConfig(ParseConfig)}
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ParseConfig {

        /**
         * 解析引擎，枚举 {@link AiKnowledgeParseEngineEnum}，空值按内置解析
         */
        private Integer engine;
        /**
         * 扫描页 OCR（仅 Docling）
         */
        private Boolean ocrEnabled;
        /**
         * 表格结构识别（仅 Docling）
         */
        private Boolean tableStructureEnabled;
        /**
         * 提取图片，缺省 true
         */
        private Boolean imageExtractEnabled;
        /**
         * 抽取图片的文字识别，缺省 false；模型见 {@link AiKnowledgeDO#getOcrModelId()}
         */
        private Boolean imageOcrEnabled;

    }

    /**
     * 上传去重配置
     *
     * 缺省值见 {@link AiKnowledgeUtils#fillDedupConfig(DedupConfig)}
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DedupConfig {

        /**
         * 策略，枚举 {@link AiKnowledgeDedupStrategyEnum}，缺省 2（按内容）
         */
        private Integer strategy;
        /**
         * 冲突动作，枚举 {@link AiKnowledgeDedupActionEnum}，缺省 0（拒绝）
         */
        private Integer action;

    }

}
