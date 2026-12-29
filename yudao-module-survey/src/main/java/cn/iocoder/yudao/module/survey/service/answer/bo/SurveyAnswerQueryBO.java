package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

// TODO @AI：我们是不是还是 reqbo、respbo 噢；其它也是类似；
/**
 * 答卷查询条件
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerQueryBO {

    /**
     * 问卷编号
     */
    private Long surveyId;
    /**
     * 是否匿名问卷；匿名时按提交日期倒序，同一天内按随机的 clientAnswerId 排，不体现提交先后
     */
    private Boolean anonymous;
    /**
     * 状态，枚举 {@link SurveyAnswerStatusEnum}
     */
    private Integer status;
    /**
     * 渠道码
     */
    private String channelCode;
    // TODO @AI：endTime 数组可以 么？
    /**
     * 提交时间下限（含）
     */
    private LocalDateTime beginEndTime;
    /**
     * 提交时间上限（含）
     */
    private LocalDateTime endEndTime;
    /**
     * 按题目筛选的条件，之间是「且」；由调用方在内存中匹配
     */
    private List<SurveyAnswerFilterReqBO> filters;

}
