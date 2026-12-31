package cn.iocoder.yudao.module.survey.framework.engine.core.check;

import lombok.Data;

/**
 * 问卷检查项，每一项都会阻断发布
 *
 * @author 芋道源码
 */
@Data
public class SurveyCheckItem {

    /**
     * 编码
     */
    private String code;
    /**
     * 提示
     */
    private String message;
    /**
     * 定位目标：question、logic、evaluation、setting、booking、respondent、query、survey
     */
    private String target;
    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 规则编号
     */
    private String ruleId;

}
