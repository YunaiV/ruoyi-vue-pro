package cn.iocoder.yudao.module.survey.service.statistics.bo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 统计计数的聚合结果
 *
 * @author 芋道源码
 */
@Data
public class SurveyStatCountRespBO {

    /**
     * 行 Key；按题目聚合时为空
     */
    private String rowKey;
    /**
     * 列 Key；按题目、行聚合时为空
     */
    private String columnKey;
    /**
     * 值；只在按值聚合时不为空
     */
    private String value;
    /**
     * 值的名称快照；只在按值聚合成员、部门选择题时不为空，取最先累加的一份答卷
     */
    private String label;
    /**
     * 答卷数，同一份答卷只计 1 次
     */
    private Long answerCount = 0L;
    /**
     * 数值的个数
     */
    private Long numCount = 0L;
    /**
     * 数值合计，没有数值时为空
     */
    private BigDecimal sumValue;
    /**
     * 最小数值，没有数值时为空
     */
    private BigDecimal minValue;
    /**
     * 最大数值，没有数值时为空
     */
    private BigDecimal maxValue;

}
