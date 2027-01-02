package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.Map;

/**
 * 问卷单个语言的译文；各字段为空时展示原文
 *
 * @author 芋道源码
 */
@Data
public class SurveyLocaleTranslation {

    /**
     * 提交按钮文案的最大长度；外文通常比中文长，因此大于原文的上限
     */
    public static final int SUBMIT_BUTTON_TEXT_MAX_LENGTH = 50;

    /**
     * 问卷标题，纯文本
     */
    private String title;
    /**
     * 问卷说明
     */
    private String description;
    /**
     * 富文本欢迎语
     */
    private String welcome;
    /**
     * 提交按钮文案，纯文本
     */
    private String submitButtonText;
    /**
     * 题目译文，Key 为题目 Key，包含子表单的子题
     */
    private Map<String, SurveyQuestionTranslation> questions;

}
