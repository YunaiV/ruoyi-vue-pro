package cn.iocoder.yudao.module.ai1.enums.workflow;

import cn.hutool.core.util.ArrayUtil;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 工作流条件分支比较方式的枚举
 *
 * 取值与图 JSON 中条件的 operator 一致（前端 WORKFLOW_CONDITION_OPERATORS），只出现在图 JSON 中，不入库
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiWorkflowConditionOperatorEnum {

    EQ("EQ", "等于", false),
    NE("NE", "不等于", false),
    GT("GT", "大于", false),
    GTE("GTE", "大于等于", false),
    LT("LT", "小于", false),
    LTE("LTE", "小于等于", false),
    CONTAINS("CONTAINS", "包含", false),
    NOT_CONTAINS("NOT_CONTAINS", "不包含", false),
    STARTS_WITH("STARTS_WITH", "开头是", false),
    ENDS_WITH("ENDS_WITH", "结尾是", false),
    EMPTY("EMPTY", "为空", true),
    NOT_EMPTY("NOT_EMPTY", "不为空", true);

    /**
     * 比较方式
     */
    private final String operator;
    /**
     * 名称
     */
    private final String name;
    /**
     * 是否只比较左值：为 true 时不需要右值
     */
    private final boolean unary;

    public static AiWorkflowConditionOperatorEnum valueOfOperator(String operator) {
        return ArrayUtil.firstMatch(item -> item.getOperator().equals(operator), values());
    }

}
