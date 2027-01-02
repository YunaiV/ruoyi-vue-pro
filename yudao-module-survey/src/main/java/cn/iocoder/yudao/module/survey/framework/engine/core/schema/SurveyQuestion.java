package cn.iocoder.yudao.module.survey.framework.engine.core.schema;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 问卷题目
 *
 * @author 芋道源码
 */
@Data
public class SurveyQuestion {

    /**
     * 题目 Key，问卷内唯一
     */
    private String key;
    /**
     * 题型编码，枚举 {@link SurveyQuestionTypeEnum}
     */
    private String type;
    /**
     * 标题，可含行内富文本与 {{q_key}} 令牌
     */
    private String title;
    /**
     * 说明
     */
    private String description;
    /**
     * 是否必填
     */
    private Boolean required;
    /**
     * 是否在公开报表、公开投票结果中展示统计，为空时展示；不影响后台的分题统计
     */
    private Boolean statEnabled;
    /**
     * 选项来源，枚举 {@link SurveyOptionSourceEnum}，为空时是静态选项；仅单选、多选、下拉单选与下拉多选支持动态选项
     */
    private String optionSource;
    /**
     * 选项绑定的系统字典类型
     */
    private String optionDictType;
    /**
     * 选项的外部接口配置
     */
    private SurveyHttpOptionConfig optionHttp;
    /**
     * 选项列表；来源为系统字典时不持久化，来源为外部接口时是拉取失败后使用的兜底快照
     */
    private List<SurveyOption> options;
    /**
     * 矩阵行列表
     */
    private List<SurveyAxis> rows;
    /**
     * 矩阵列列表
     */
    private List<SurveyAxis> cols;
    /**
     * 填空项列表
     */
    private List<SurveyAxis> blanks;
    /**
     * 子表单子题列表
     */
    private List<SurveyQuestion> children;
    /**
     * 题型专属属性
     */
    private Map<String, Object> props;

}
