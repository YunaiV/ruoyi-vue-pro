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
    public Set<Long> getLecturerIds(Long userId, Boolean queryAll) {
        if (Boolean.TRUE.equals(queryAll)) {
            validateQueryAll(userId, LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL);
            return null;
        }
        return getLecturerIdsByUserId(userId);
    }

    @Override
    public Set<Long> getCourseIds(Long userId, Boolean queryAll, String permission) {
        if (Boolean.TRUE.equals(queryAll)) {
            validateQueryAll(userId, permission);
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
    public void validateScheduleOwner(Long userId, LmsPlanScheduleDO schedule) {
        if (permissionApi.hasAnyPermissions(userId, LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL)
                || getLecturerIdsByUserId(userId).contains(schedule.getLecturerId())) {
            return;
        }
        throw exception(TEACHING_NOT_OWNER);
    }

    @Override
    public void validateCourseOwner(Long userId, Long courseId, String permission) {
        if (permissionApi.hasAnyPermissions(userId, permission)
                || getCourseIds(userId, false, permission).contains(courseId)) {
            return;
        }
        throw exception(TEACHING_NOT_OWNER);
    }

    @VisibleForTesting
    void validateQueryAll(Long userId, String permission) {
        if (!permissionApi.hasAnyPermissions(userId, permission)) {
            throw exception(TEACHING_QUERY_ALL_DENIED);
        }
    }

    private Set<Long> getLecturerIdsByUserId(Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        List<LmsLecturerDO> lecturers = lecturerService.getLecturerListByUserId(userId);
        return convertSet(lecturers, LmsLecturerDO::getId);
    }

}
