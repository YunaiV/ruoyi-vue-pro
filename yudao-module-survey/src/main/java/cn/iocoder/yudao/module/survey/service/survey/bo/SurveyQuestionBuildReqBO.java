package cn.iocoder.yudao.module.survey.service.survey.bo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 待生成题目的描述，来源为 Excel 导入与 AI 生成
 *
 * @author 芋道源码
 */
@Data
public class SurveyQuestionBuildReqBO {

    /**
     * 题型编码
     */
    private String type;
    /**
     * 标题，纯文本
     */
    private String title;
    /**
     * 说明，纯文本
     */
    private String description;
    /**
     * 是否必填
     */
    private Boolean required;
    /**
     * 选项列表；矩阵单选、矩阵多选为列
     */
    private List<String> options;
    /**
     * 矩阵行列表
     */
    private List<String> rows;
    /**
     * 最小值
     */
    private BigDecimal min;
    /**
     * 最大值
     */
    private BigDecimal max;

}
