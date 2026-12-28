package cn.iocoder.yudao.module.lms.service.permission;

import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;

import java.util.Set;

// TODO @AI：service 接口，不写明细注释，实现类有必要才写噢；
/**
 * LMS 教学权限 Service 接口：校验「本人负责的课程或场次」或「查看全部」权限
 *
 * @author 芋道源码
 */
public interface LmsTeachingPermissionService {

    /**
     * 查询用户允许查看的讲师编号
     *
     * @param userId   用户编号
     * @param queryAll 是否查看全部
     * @return 讲师编号；返回 null 表示不限制
     */
    Set<Long> getLecturerIds(Long userId, Boolean queryAll);

    /**
     * 查询用户允许查看的课程编号
     *
     * @param userId     用户编号
     * @param queryAll   是否查看全部
     * @param permission 查看全部所需的权限标识
     * @return 课程编号；返回 null 表示不限制
     */
    Set<Long> getCourseIds(Long userId, Boolean queryAll, String permission);

    /**
     * 校验用户是否负责该场次，或拥有查看全部授课安排的权限
     *
     * @param userId   用户编号
     * @param schedule 排课
     */
    void validateScheduleOwner(Long userId, LmsPlanScheduleDO schedule);

    /**
     * 校验用户是否负责该课程，或拥有查看全部的权限
     *
     * @param userId     用户编号
     * @param courseId   课程编号
     * @param permission 查看全部所需的权限标识
     */
    void validateCourseOwner(Long userId, Long courseId, String permission);

}
