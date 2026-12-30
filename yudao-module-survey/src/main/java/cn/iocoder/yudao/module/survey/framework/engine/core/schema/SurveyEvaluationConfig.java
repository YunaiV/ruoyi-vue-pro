package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 轻测评配置
 *
 * @author 芋道源码
 */
@Data
public class SurveyEvaluationConfig {

    /**
     * 是否开启
     */
    private Boolean enabled;
    /**
     * 交卷后是否展示逐题得分明细
     */
    private Boolean showQuestionDetail;
    /**
     * 计分题列表
     */
    private List<SurveyEvaluationItem> items;
    /**
     * 维度列表，最多 10 个
     */
    private List<SurveyEvaluationDimension> dimensions;
    /**
     * 总分等级列表
     */
    private List<SurveyEvaluationLevel> levels;

}
