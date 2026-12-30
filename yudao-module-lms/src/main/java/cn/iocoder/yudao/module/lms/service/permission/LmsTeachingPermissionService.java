package cn.iocoder.yudao.module.lms.service.permission;

import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;

import java.util.Set;

/**
 * LMS 教学权限 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsTeachingPermissionService {

    /**
     * 查询用户允许查看的讲师编号
     *
     * @param queryAll 是否查看全部
     * @param userId   用户编号
     * @return 讲师编号；返回 null 表示不限制
     */
    Set<Long> getLecturerIds(Boolean queryAll, Long userId);

    /**
     * 查询用户作为协作者/助教的计划编号
     *
     * @param queryAll 是否查看全部
     * @param userId   用户编号
     * @return 计划编号；返回 null 表示不限制
     */
    Set<Long> getAssistantPlanIds(Boolean queryAll, Long userId);

    /**
     * 查询用户允许查看的课程编号
     *
     * @param queryAll   是否查看全部
     * @param permission 查看全部所需的权限标识
     * @param userId     用户编号
     * @return 课程编号；返回 null 表示不限制
     */
    Set<Long> getCourseIds(Boolean queryAll, String permission, Long userId);

    /**
     * 校验用户是否负责该场次，或拥有查看全部授课安排的权限
     *
     * @param schedule 排课
     * @param userId   用户编号
     */
    void validateScheduleOwner(LmsPlanScheduleDO schedule, Long userId);

    /**
     * 校验用户是否负责该课程，或拥有查看全部的权限
     *
     * @param courseId   课程编号
     * @param permission 查看全部所需的权限标识
     * @param userId     用户编号
     */
    void validateCourseOwner(Long courseId, String permission, Long userId);

}
