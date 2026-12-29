package cn.iocoder.yudao.module.lms.service.permission;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 教学权限 Service 实现类
 *
 * 校验「本人负责的课程或场次」或「查看全部」权限；实时按 lms_lecturer.user_id 判断归属，讲师改绑用户后原用户立即失去权限
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsTeachingPermissionServiceImpl implements LmsTeachingPermissionService {

    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsCourseService courseService;

    @Resource
    private PermissionApi permissionApi;

    @Override
    public Set<Long> getLecturerIds(Boolean queryAll, Long userId) {
        if (Boolean.TRUE.equals(queryAll)) {
            validateQueryAll(LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL, userId);
            return null;
        }
        return getLecturerIdsByUserId(userId);
    }

    @Override
    public Set<Long> getCourseIds(Boolean queryAll, String permission, Long userId) {
        if (Boolean.TRUE.equals(queryAll)) {
            validateQueryAll(permission, userId);
            return null;
        }
        Set<Long> lecturerIds = getLecturerIdsByUserId(userId);
        if (CollUtil.isEmpty(lecturerIds)) {
            return Collections.emptySet();
        }
        List<LmsCourseDO> courses = courseService.getCourseListByLecturerIds(lecturerIds);
        return convertSet(courses, LmsCourseDO::getId);
    }

    @Override
    public void validateScheduleOwner(LmsPlanScheduleDO schedule, Long userId) {
        if (permissionApi.hasAnyPermissions(userId, LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL)
                || getLecturerIdsByUserId(userId).contains(schedule.getLecturerId())) {
            return;
        }
        throw exception(TEACHING_NOT_OWNER);
    }

    @Override
    public void validateCourseOwner(Long courseId, String permission, Long userId) {
        if (permissionApi.hasAnyPermissions(userId, permission)
                || getCourseIds(false, permission, userId).contains(courseId)) {
            return;
        }
        throw exception(TEACHING_NOT_OWNER);
    }

    @VisibleForTesting
    void validateQueryAll(String permission, Long userId) {
        if (!permissionApi.hasAnyPermissions(userId, permission)) {
            throw exception(TEACHING_QUERY_ALL_DENIED);
        }
    }

    /**
     * 查询用户绑定的讲师编号
     *
     * @param userId 用户编号，允许为空
     * @return 讲师编号；没有绑定讲师时为空集合
     */
    private Set<Long> getLecturerIdsByUserId(Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        List<LmsLecturerDO> lecturers = lecturerService.getLecturerListByUserId(userId);
        return convertSet(lecturers, LmsLecturerDO::getId);
    }

}
