package cn.iocoder.yudao.module.survey.service.answer.bo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 答卷按题目筛选的条件
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerFilterReqBO {

    // TODO @AI：枚举类？
    /**
     * 操作符：等于
     */
    public static final String OP_EQ = "eq";
    /**
     * 操作符：包含
     */
    public static final String OP_LIKE = "like";
    /**
     * 操作符：大于等于
     */
    public static final String OP_GTE = "gte";
    /**
     * 操作符：小于等于
     */
    public static final String OP_LTE = "lte";

    /**
     * 题目 Key 或系统投影键
     */
    private String questionKey;
    /**
     * 行 Key；为空时不限行
     */
    private String rowKey;
    /**
     * 列 Key；为空时不限列
     */
    private String colKey;
    /**
     * 操作符：eq、like、gte、lte
     */
    private String op;
    /**
     * 比较值，按投影规则归一化
     */
    private String value;
    /**
     * 数值比较值；不为空时按数值列比较
     */
    private BigDecimal numValue;

}
