package cn.iocoder.yudao.module.survey.service.survey.bo;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import lombok.Data;

import java.time.LocalDateTime;

// TODO @AI：my =》portal？对齐下风格？
/**
 * 员工视角的内部问卷
 *
 * @author 芋道源码
 */
@Data
public class SurveyMyRespBO {

    /**
     * 问卷编号
     */
    private Long surveyId;
    /**
     * 问卷标题
     */
    private String title;
    /**
     * 是否匿名
     */
    private Boolean anonymous;
    /**
     * 状态
     *
     * 枚举 {@link SurveyStatusEnum}
     */
    private Integer status;
    /**
     * 访问模式
     *
     * 枚举 {@link SurveyAccessModeEnum}
     */
    private Integer accessMode;
    /**
     * 内部投放范围
     *
     * 枚举 {@link SurveyRespondentScopeEnum}
     */
    private Integer respondentScope;
    /**
     * 收集开始时间
     */
    private LocalDateTime startTime;
    /**
     * 收集截止时间
     */
    private LocalDateTime endTime;
    /**
     * 每人限填次数
     */
    private Integer perRespondentLimit;
    /**
     * 最大有效回收总数；0 表示不限制
     */
    private Integer maxAnswerCount;
    /**
     * 正式有效答卷数
     */
    private Integer answerCount;
    /**
     * 本人已提交次数
     */
    private Integer submitCount;
    /**
     * 本人最后提交时间，匿名问卷为空
     */
    private LocalDateTime lastSubmitTime;
    /**
     * 填报对象来源
     *
     * 枚举 {@link SurveyRespondentSourceEnum}
     */
    private Integer source;

}
