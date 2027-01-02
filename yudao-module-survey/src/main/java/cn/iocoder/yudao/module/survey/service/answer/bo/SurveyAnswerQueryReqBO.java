package cn.iocoder.yudao.module.survey.service.answer.bo;

import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 答卷查询条件
 *
 * @author 芋道源码
 */
@Data
public class SurveyAnswerQueryReqBO {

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
     * 状态列表，枚举 {@link SurveyAnswerStatusEnum}；为空时不限
     */
    private Collection<Integer> statuses;
    /**
     * 审核状态，枚举 {@link SurveyAnswerAuditStatusEnum}
     */
    private Integer auditStatus;
    /**
     * 是否已核销
     */
    private Boolean checkedIn;
    /**
     * 核销码
     */
    private String checkInCode;
    /**
     * 渠道码
     */
    private String channelCode;
    /**
     * 提交时间范围（含两端）
     */
    private LocalDateTime[] endTime;
    /**
     * 更新时间范围（含两端）
     */
    private LocalDateTime[] updateTime;
    /**
     * 按题目筛选的条件；数据库只用它缩小范围，精确匹配由调用方在内存中完成
     */
    private List<SurveyAnswerFilterReqBO> filters;
    /**
     * 题目条件之间的关系，枚举 {@link SurveyAnswerFilterLogicEnum}；为空时按「且」处理
     */
    private String filterLogic;

}
