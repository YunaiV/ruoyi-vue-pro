package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 答卷质量规则
 *
 * @author 芋道源码
 */
@Data
public class SurveyQualityConfig {

    /**
     * 最短作答时长，单位：秒
     */
    private Integer minDurationSec;
    /**
     * 是否检测矩阵直线作答
     */
    private Boolean detectStraightLine;
    /**
     * 注意力检测题，最多 5 道
     */
    private List<SurveyAttention> attentionChecks;

}
