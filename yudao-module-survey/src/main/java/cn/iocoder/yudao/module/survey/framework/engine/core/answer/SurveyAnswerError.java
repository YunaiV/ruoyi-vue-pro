package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import lombok.Data;

/**
 * 答案校验错误
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerError {

    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 行 Key
     */
    private String rowKey;
    /**
     * 列 Key
     */
    private String columnKey;
    /**
     * 错误编码
     */
    private String code;
    /**
     * 错误提示
     */
    private String message;

}
