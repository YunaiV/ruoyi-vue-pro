package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 逻辑求值结果
 *
 * @author 芋道源码
 */
@Data
public class SurveyEvaluateResult {

    /**
     * 可见题目 Key，按题序
     */
    private List<String> visibleKeys;
    /**
     * 受 show_options 控制的有效选项
     */
    private Map<String, List<String>> options;
    /**
     * 受 show_options 控制的有效矩阵行
     */
    private Map<String, List<String>> rows;
    /**
     * 提前结束方式：valid、screen，未结束为空
     */
    private String finish;
    /**
     * 触发结束的题目 Key
     */
    private String finishKey;
    /**
     * 可见公式题的计算值，空值保留 null
     */
    private Map<String, BigDecimal> formulas;

}
