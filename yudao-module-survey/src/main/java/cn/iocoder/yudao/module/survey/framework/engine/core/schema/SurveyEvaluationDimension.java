package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 轻测评维度
 *
 * @author 芋道源码
 */
@Data
public class SurveyEvaluationDimension {

    /**
     * 维度 Key
     */
    private String key;
    /**
     * 维度名
     */
    private String name;
    /**
     * 等级列表
     */
    private List<SurveyEvaluationLevel> levels;

}
