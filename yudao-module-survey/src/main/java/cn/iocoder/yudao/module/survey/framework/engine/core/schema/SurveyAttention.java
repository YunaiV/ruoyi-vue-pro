package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

import java.util.List;

/**
 * 注意力检测题
 *
 * @author 芋道源码
 */
@Data
public class SurveyAttention {

    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 期望答案
     */
    private List<String> expectedKeys;

}
