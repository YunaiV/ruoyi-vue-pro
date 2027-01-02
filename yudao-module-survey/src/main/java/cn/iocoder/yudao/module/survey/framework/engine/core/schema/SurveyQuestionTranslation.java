package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.Map;

/**
 * 问卷题目的译文；各字段为空时展示原文
 *
 * @author 芋道源码
 */
@Data
public class SurveyQuestionTranslation {

    /**
     * 标题，可含行内富文本与 {{q_key}} 令牌
     */
    private String title;
    /**
     * 说明
     */
    private String description;
    /**
     * 正文：文字说明的内容，或横向填空的句子
     */
    private String content;
    /**
     * 输入提示
     */
    private String placeholder;
    /**
     * 选项文案，Key 为选项 Key；包含级联的下级选项，以及矩阵列、填空项内的选项
     */
    private Map<String, String> options;
    /**
     * 矩阵行文案，Key 为矩阵行 Key
     */
    private Map<String, String> rows;
    /**
     * 矩阵列文案，Key 为矩阵列 Key；填空题为填空项 Key
     */
    private Map<String, String> columns;
    /**
     * 量表、滑块最低分一端的文案
     */
    private String minLabel;
    /**
     * 量表、滑块最高分一端的文案
     */
    private String maxLabel;
    /**
     * 「其他」选项补充内容的输入提示，纯文本
     */
    private String otherPlaceholder;

}
