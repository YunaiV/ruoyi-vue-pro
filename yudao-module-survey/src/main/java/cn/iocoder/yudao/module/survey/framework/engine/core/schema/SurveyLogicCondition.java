package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import lombok.Data;

/**
 * 问卷逻辑条件
 *
 * @author 芋道源码
 */
@Data
public class SurveyLogicCondition {

    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 矩阵行 Key
     */
    private String rowKey;
    /**
     * 矩阵列 Key
     */
    private String colKey;
    /**
     * 操作符
     */
    private String op;
    /**
     * 比较值
     */
    private Object value;

}
