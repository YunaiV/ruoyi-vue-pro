package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 答卷统计明细，由答案在内存中展开，不落库
 *
 * @author 芋道源码
 */
@Data
public class SurveyItem {

    /**
     * 答卷编号；只在统计多份答卷时填充
     */
    private Long answerId;
    /**
     * 题目 Key 或系统投影键
     */
    private String questionKey;
    /**
     * 行 Key
     */
    private String rowKey = "";
    /**
     * 列 Key
     */
    private String colKey = "";
    /**
     * 超长文本所在的列 Key；仅超长文本有值，此时 colKey 固定为 {@link SurveyItemProjector#COL_LONG}
     */
    // TODO @AI：是不是不要缩写？column？longColumnKey？其它类似的，也一起处理下，包括静态变量啥的；
    private String longColKey;
    /**
     * 值
     */
    private String value = "";
    // TODO @AI：numberValue？是不是其它类似也处理下？
    /**
     * 数值
     */
    private BigDecimal numValue;

}
