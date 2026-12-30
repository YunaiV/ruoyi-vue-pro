package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterOperatorEnum;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 答卷按题目筛选的条件
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerFilterReqBO {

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
     * 操作符，枚举 {@link SurveyAnswerFilterOperatorEnum}
     */
    // TODO @AI：op 是不是不要缩写；operator；其它类似的也处理下；
    private String op;
    /**
     * 比较值，按投影规则归一化；区间时为起始值，「为空」「不为空」时没有值
     */
    private String value;
    /**
     * 区间的结束值，按投影规则归一化；仅区间有值
     */
    private String value2;
    /**
     * 数值比较值；不为空时按数值列比较
     */
    private BigDecimal numValue;
    /**
     * 区间的结束数值；仅数值区间有值
     */
    private BigDecimal numValue2;

}
