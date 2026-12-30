package cn.iocoder.yudao.module.lms.service.study.bo;

import lombok.Data;

/**
 * 学员学习时长排行 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentUserRankRespBO {

    /**
     * 学员用户编号
     */
    private Long userId;
    /**
     * 有效学习时长，单位：秒
     */
    private Long effectiveDuration;
    /**
     * 完成课程数
     */
    private Long finishedCourseCount;
    /**
     * 选课总数
     */
    private Long totalCourseCount;

}
