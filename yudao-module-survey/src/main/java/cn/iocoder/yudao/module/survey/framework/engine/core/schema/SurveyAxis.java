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
    /**
     * 文本格式，为空时不限制；仅多项填空、横向填空的文本类型填空项生效
     *
     * 参见 SurveyFormatUtils 的 TEXT_FORMATS
     */
    private String format;
    /**
     * 最少字数，生效范围同 {@link #format}
     */
    private Integer minLength;
    /**
     * 最多字数，生效范围同 {@link #format}
     */
    private Integer maxLength;

}
