package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 矩阵行、列与填空项
 *
 * @author 芋道源码
 */
@Data
public class SurveyAxis {

    /**
     * Key
     */
    private String key;
    /**
     * 文案
     */
    private String label;
    /**
     * 是否必填
     */
    private Boolean required;
    /**
     * 列或填空类型：text、number、select、radio、checkbox、date
     */
    private String type;
    /**
     * 列选项
     */
    private List<SurveyOption> options;
    /**
     * 占位提示
     */
    private String placeholder;

}
