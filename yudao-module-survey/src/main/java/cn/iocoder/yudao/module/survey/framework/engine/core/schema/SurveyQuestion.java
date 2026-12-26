package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import cn.iocoder.yudao.module.survey.enums.project.SurveyQuestionTypeEnum;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 问卷题目
 *
 * @author 芋道源码
 */
@Data
public class SurveyQuestion {

    /**
     * 题目 Key，问卷内唯一
     */
    private String key;
    /**
     * 题型编码，枚举 {@link SurveyQuestionTypeEnum}
     */
    private String type;
    /**
     * 标题，可含行内富文本与 {{q_key}} 令牌
     */
    private String title;
    /**
     * 说明
     */
    private String description;
    /**
     * 是否必填
     */
    private Boolean required;
    /**
     * 选项列表
     */
    private List<SurveyOption> options;
    /**
     * 矩阵行列表
     */
    private List<SurveyAxis> rows;
    /**
     * 矩阵列列表
     */
    private List<SurveyAxis> cols;
    /**
     * 填空项列表
     */
    private List<SurveyAxis> blanks;
    /**
     * 子表单子题列表
     */
    private List<SurveyQuestion> children;
    /**
     * 题型专属属性
     */
    private Map<String, Object> props;

}
