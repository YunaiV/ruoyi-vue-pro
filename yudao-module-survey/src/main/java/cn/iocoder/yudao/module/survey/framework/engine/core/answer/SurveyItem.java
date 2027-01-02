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
    private String columnKey = "";
    /**
     * 超长文本所在的列 Key；仅超长文本有值，此时 columnKey 固定为 {@link SurveyItemProjector#COLUMN_LONG}
     */
    private String longColumnKey;
    /**
     * 值
     */
    private String value = "";
    /**
     * 值的名称快照；仅成员、部门选择题与动态选项题有值，其它题型的名称取自题目
     */
    private String label;
    /**
     * 数值
     */
    private BigDecimal numberValue;

}
