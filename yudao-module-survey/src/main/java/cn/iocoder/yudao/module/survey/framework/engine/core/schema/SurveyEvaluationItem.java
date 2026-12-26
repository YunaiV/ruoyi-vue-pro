package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 轻测评计分题
 *
 * @author 芋道源码
 */
@Data
public class SurveyEvaluationItem {

    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 所属维度 Key
     */
    private String dimensionKey;
    /**
     * 计分方式：OPTION_SUM、ALL_CORRECT、MATRIX_ROW、NUMBER_VALUE
     */
    private String mode;
    /**
     * 选项或矩阵列的分值
     */
    private Map<String, BigDecimal> scores;
    /**
     * 正确选项
     */
    private List<String> correctKeys;
    /**
     * 全对得分
     */
    private BigDecimal fullScore;
    /**
     * 数值系数，默认 1
     */
    private BigDecimal factor;

}
