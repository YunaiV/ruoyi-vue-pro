package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 问卷内容定义
 *
 * @author 芋道源码
 */
@Data
public class SurveySchema {

    /**
     * 富文本欢迎语
     */
    private String welcome;
    /**
     * 题目列表，数组顺序即题序
     */
    private List<SurveyQuestion> questions;
    /**
     * 逻辑规则列表
     */
    private List<SurveyLogicRule> logicRules;
    /**
     * 外观配置
     */
    private SurveyStyleConfig style;
    /**
     * 测评配置
     */
    private SurveyEvaluationConfig evaluation;
    /**
     * 多语言配置；为空时只有一种语言
     */
    private SurveyI18nConfig i18n;

}
