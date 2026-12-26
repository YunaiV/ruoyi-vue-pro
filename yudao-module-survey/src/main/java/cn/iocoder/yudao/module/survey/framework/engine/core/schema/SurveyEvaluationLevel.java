package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 轻测评等级，区间左闭右开
 *
 * @author 芋道源码
 */
@Data
public class SurveyEvaluationLevel {

    /**
     * 等级 Key
     */
    private String key;
    /**
     * 等级名
     */
    private String name;
    /**
     * 下限（含）
     */
    private BigDecimal min;
    /**
     * 上限（不含），为空表示不限
     */
    private BigDecimal max;
    /**
     * 评语
     */
    private String description;

}
