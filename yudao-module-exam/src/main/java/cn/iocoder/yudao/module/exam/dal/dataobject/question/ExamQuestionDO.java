package cn.iocoder.yudao.module.exam.dal.dataobject.question;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 考试试题 DO
 *
 * @author 芋道源码
 */
@TableName(value = "exam_question", autoResultMap = true)
@KeySequence("exam_question_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExamQuestionDO extends TenantBaseDO {

    /**
     * 知识点编号 - 未设置
     */
    public static final Long KNOWLEDGE_ID_NONE = 0L;
    /**
     * Excel 导入的行数上限
     */
    public static final int EXCEL_IMPORT_MAX_COUNT = 1000;
    /**
     * 题干音频、视频地址的最大长度
     */
    public static final int MEDIA_URL_MAX_LENGTH = 512;
    /**
     * 考场听力播放次数的上限
     */
    public static final int AUDIO_PLAY_LIMIT_MAX = 20;

    /**
     * 试题编号
     */
    @TableId
    private Long id;
    /**
     * 题库编号
     *
     * 关联 {@link ExamBankDO#getId()}
     */
    private Long bankId;
    /**
     * 知识点编号；{@link #KNOWLEDGE_ID_NONE} 表示未设置
     *
     * 关联 {@link ExamCategoryDO#getId()}
     */
    private Long knowledgeId;
    /**
     * 题型
     *
     * 枚举 {@link ExamQuestionTypeEnum}
     */
    private Integer type;
    /**
     * 难度
     *
     * 枚举 {@link ExamQuestionDifficultyEnum}
     */
    private Integer difficulty;
    /**
     * 题干（HTML 格式）
     */
    private String stem;
    /**
     * 选项列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Option> options;
    /**
     * 标准答案
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private StandardAnswer standardAnswer;
    /**
     * 判分规则
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ScoreRule scoreRule;
    /**
     * 多媒体配置；未配置音频、视频时，为空或空对象
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private MediaConfig mediaConfig;
    /**
     * 答案解析（HTML 格式）
     */
    private String analysis;
    /**
     * 是否允许上传附件；仅 {@link ExamQuestionTypeEnum#ESSAY} 使用
     */
    private Boolean allowAttachment;
    /**
     * 默认分值
     */
    private BigDecimal defaultScore;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

    /**
     * 试题选项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Option {

        /**
         * 选项标识；例如 A、B，判断题固定为 TRUE、FALSE
         */
        private String key;
        /**
         * 选项内容
         */
        private String content;

    }

    /**
     * 标准答案
     */
    @Data
    public static class StandardAnswer {

        /**
         * 正确选项标识数组；单选题、多选题、判断题使用
         */
        private List<String> values;
        /**
         * 每个空的可接受答案数组；填空题使用
         */
        private List<List<String>> blanks;
        /**
         * 参考答案；简答题使用
         */
        private String text;
        /**
         * 得分关键词数组；简答题使用，每个元素为 1 个得分点，多个同义词用 | 分隔
         */
        private List<String> keywords;

    }

    /**
     * 判分规则
     */
    @Data
    public static class ScoreRule {

        /**
         * 多选题漏选判分方式
         *
         * 枚举 {@link ExamPartialScoreModeEnum}
         */
        private Integer partialScoreMode;
        /**
         * 填空题是否按空位顺序匹配
         */
        private Boolean blankOrdered;
        /**
         * 是否忽略大小写
         */
        private Boolean ignoreCase;
        /**
         * 填空题是否按包含匹配；默认 false 为精确匹配，true 时作答包含任一标准答案即算该空答对
         */
        private Boolean blankContain;
        /**
         * 填空题各空的权重数组，与 {@link StandardAnswer#getBlanks()} 一一对应；为空时每空均分
         */
        private List<BigDecimal> blankWeights;
        /**
         * 简答题是否按关键词判分
         */
        private Boolean keywordAutoScore;
        /**
         * 简答题各得分点的权重数组，与 {@link StandardAnswer#getKeywords()} 一一对应；为空时各得分点均分
         */
        private List<BigDecimal> keywordWeights;

    }

    /**
     * 多媒体配置
     */
    @Data
    public static class MediaConfig {

        /**
         * 题干音频地址
         */
        private String audioUrl;
        /**
         * 考场听力最大播放次数，范围为 1 到 {@link #AUDIO_PLAY_LIMIT_MAX}；为空或小于等于 0 表示不限制
         */
        private Integer audioPlayLimit;
        /**
         * 题干视频地址
         */
        private String videoUrl;

    }

    /**
     * 试题快照
     *
     * 使用方：
     * 1. {@link ExamPaperQuestionDO#getSnapshot()}：发布试卷时，冻结试题内容
     * 2. {@link ExamAnswerQuestionDO#getSnapshot()}：考生开考抽题时，从试卷试题的快照复制
     * 3. ExamPracticeServiceImpl：刷题判分时，由 {@link ExamQuestionDO} 临时转换后传入判分引擎，不存储
     *
     * 与 {@link ExamQuestionDO} 的差异：只保留作答、展示、判分所需的 8 个字段，
     * 不含 id、bankId、knowledgeId、difficulty、defaultScore、status 等题库管理字段，
     * 避免原题修改或删除后，影响历史试卷与答卷
     */
    @Data
    public static class Snapshot {

        /**
         * 题型
         *
         * 枚举 {@link ExamQuestionTypeEnum}
         */
        private Integer type;
        /**
         * 题干（HTML 格式）
         */
        private String stem;
        /**
         * 选项列表
         */
        private List<Option> options;
        /**
         * 标准答案
         */
        private StandardAnswer standardAnswer;
        /**
         * 判分规则
         */
        private ScoreRule scoreRule;
        /**
         * 多媒体配置
         */
        private MediaConfig mediaConfig;
        /**
         * 答案解析（HTML 格式）
         */
        private String analysis;
        /**
         * 是否允许上传附件
         */
        private Boolean allowAttachment;

    }

}
