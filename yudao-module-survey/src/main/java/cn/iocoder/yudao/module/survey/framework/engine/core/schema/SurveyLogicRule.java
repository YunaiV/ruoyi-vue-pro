package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 问卷逻辑规则
 *
 * @author 芋道源码
 */
@Data
public class SurveyLogicRule {

    /**
     * 规则编号
     */
    private String id;
    /**
     * 动作：show、jump、finish_valid、finish_screen、show_options、set_value
     */
    private String action;
    /**
     * 条件关系：all、any
     */
    private String match;
    /**
     * 条件列表
     */
    private List<SurveyLogicCondition> conditions;
    /**
     * show 的目标题；jump 仅取第一个
     */
    private List<String> targets;
    /**
     * jump、finish 的触发题
     */
    private String anchor;
    /**
     * show_options 的来源题
     */
    private String sourceQuestionKey;
    /**
     * show_options、set_value 的目标题
     */
    private String targetQuestionKey;
    /**
     * show_options 作用对象：options、matrix_rows
     */
    private String applyTo;
    /**
     * show_options 模式：selected、unselected
     */
    private String mode;
    /**
     * set_value 写入的值：选择题为 {"keys": [选项 Key]}，判断题为布尔值，文本题为字符串，数值题为数字
     */
    private Object setValue;
    /**
     * set_value 的条件不再满足时，是否清空目标题；NULL 表示不清空
     */
    private Boolean clearOnUnmatch;

}
