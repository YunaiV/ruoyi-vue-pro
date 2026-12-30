package cn.iocoder.yudao.module.lms.service.study.bo;

import lombok.Data;

/**
 * 学员学习总览 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentUserSummaryRespBO {

    /**
     * 总选课数，不含退课与试学
     */
    private Integer totalCourseCount;
    /**
     * 已完课数
     */
    private Integer finishedCourseCount;
    /**
     * 学习中数
     */
    private Integer learningCourseCount;
    /**
     * 总有效学习时长，单位：秒
     */
    private Long totalEffectiveDuration;

}
