package cn.iocoder.yudao.module.survey.framework.engine.core.score;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 轻测评得分
 *
 * @author 芋道源码
 */
@Data
public class SurveyScoreResult {

    /**
     * 总分
     */
    private BigDecimal total;
    /**
     * 理论最低分
     */
    private BigDecimal min;
    /**
     * 理论最高分
     */
    private BigDecimal max;
    /**
     * 总分等级 Key
     */
    private String levelKey;
    /**
     * 总分等级名
     */
    private String levelName;
    /**
     * 总分评语
     */
    private String levelDescription;
    /**
     * 维度得分列表
     */
    private List<Dimension> dimensions;
    /**
     * 逐题得分明细；仅开启 showQuestionDetail 时返回
     */
    private List<Question> questions;

    /**
     * 维度得分
     *
     * @author 芋道源码
     */
    @Data
    public static class Dimension {

        /**
         * 维度 Key
         */
        private String key;
        /**
         * 维度名
         */
        private String name;
        /**
         * 得分
         */
        private BigDecimal score;
        /**
         * 理论最低分
         */
        private BigDecimal min;
        /**
         * 理论最高分
         */
        private BigDecimal max;
        /**
         * 得分率，0 至 100，两位小数；理论最高分不大于 0 时为空
         */
        private BigDecimal rate;
        /**
         * 等级 Key
         */
        private String levelKey;
        /**
         * 等级名
         */
        private String levelName;
        /**
         * 评语
         */
        private String levelDescription;

    }

    /**
     * 逐题得分明细
     *
     * @author 芋道源码
     */
    @Data
    public static class Question {

        /**
         * 题目 Key
         */
        private String questionKey;
        /**
         * 题号；按填报人可见的可作答题顺序，从 1 开始
         */
        private Integer number;
        /**
         * 纯文本题干
         */
        private String title;
        /**
         * 得分
         */
        private BigDecimal score;
        /**
         * 理论最低分
         */
        private BigDecimal min;
        /**
         * 理论最高分
         */
        private BigDecimal max;
        /**
         * 作答的可读文本；未作答时为空串
         */
        private String answerText;
        /**
         * 是否得满分；理论最高分不大于 0 时为否
         */
        private Boolean fullScore;

    }

}
