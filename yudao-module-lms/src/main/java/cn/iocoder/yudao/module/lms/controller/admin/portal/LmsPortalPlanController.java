package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ExpressionRateLimiterKeyResolver;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心我的计划")
@RestController
@RequestMapping("/lms/portal/plan")
@Validated
public class LmsPortalPlanController {

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsPlanAttendanceService attendanceService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @GetMapping("/page")
    @Operation(summary = "查询我的计划分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<PageResult<LmsPortalPlanRespVO>> getMyPlanPage(@Valid LmsPortalPlanPageReqVO pageReqVO) {
        PageResult<LmsPlanUserDO> pageResult = planUserService.getMyPlanUserPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildPlanList(pageResult.getList(), getLoginUserId()), pageResult.getTotal()));
    }

    @PostMapping("/sign-in")
    @Operation(summary = "自助签到", description = "扫码与手工输入使用同一口令")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    // 按场次、用户限流。不使用 UserRateLimiterKeyResolver：它的 Key 包含方法参数，每换一个口令都会重新计数，无法防止口令被穷举
    @RateLimiter(time = 10, timeUnit = TimeUnit.MINUTES, count = 10, message = "签到过于频繁，请 10 分钟后再试",
            keyResolver = ExpressionRateLimiterKeyResolver.class,
            keyArg = "'lms-sign-in:' + #signInReqVO.scheduleId + ':' "
                    + "+ T(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils).getLoginUserId()")
    public CommonResult<Boolean> signIn(@Valid @RequestBody LmsPortalSignInReqVO signInReqVO) {
        attendanceService.signIn(signInReqVO, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalPlanRespVO> buildPlanList(List<LmsPlanUserDO> planUsers, Long userId) {
        if (CollUtil.isEmpty(planUsers)) {
            return Collections.emptyList();
        }
        // 1. 查询计划、课程、选课、排课与考勤
        Set<Long> planIds = convertSet(planUsers, LmsPlanUserDO::getPlanId);
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(planIds);
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(planIds);
        Map<Long, List<LmsPlanCourseDO>> planCourseMap = convertMultiMap(planCourses, LmsPlanCourseDO::getPlanId);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(planCourses, LmsPlanCourseDO::getCourseId));
        List<LmsEnrollmentDO> enrollments = enrollmentService.getEnrollmentListByUserIdAndPlanIds(userId, planIds);
        Map<Long, List<LmsEnrollmentDO>> enrollmentMap = convertMultiMap(enrollments, LmsEnrollmentDO::getPlanId);
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleListByPlanIds(planIds);
        Map<Long, List<LmsPlanScheduleDO>> scheduleMap = convertMultiMap(schedules, LmsPlanScheduleDO::getPlanId);
        Map<Long, LmsPlanAttendanceDO> attendanceMap = attendanceService.getAttendanceMapByUserId(userId, planIds);
        // 2. 拼接数据
        return convertList(planUsers, planUser -> {
            LmsPlanDO plan = planMap.get(planUser.getPlanId());
            if (plan == null) {
                return null;
            }
            Map<Long, LmsEnrollmentDO> courseEnrollmentMap = convertMap(enrollmentMap.get(plan.getId()), LmsEnrollmentDO::getCourseId);
            return BeanUtils.toBean(plan, LmsPortalPlanRespVO.class)
                    .setPlanId(plan.getId()).setPlanStatus(plan.getStatus())
                    .setStatus(planUser.getStatus()).setSource(planUser.getSource())
                    .setProgress(planUser.getProgress()).setFinishTime(planUser.getFinishTime())
                    .setCourses(buildPlanCourseList(planCourseMap.get(plan.getId()), courseMap, courseEnrollmentMap))
                    .setSchedules(buildPlanScheduleList(plan, planUser, scheduleMap.get(plan.getId()), attendanceMap));
        });
    }

    private List<LmsPortalPlanRespVO.Course> buildPlanCourseList(List<LmsPlanCourseDO> planCourses, Map<Long, LmsCourseDO> courseMap,
                                                                 Map<Long, LmsEnrollmentDO> enrollmentMap) {
        return convertList(planCourses, planCourse -> {
            LmsPortalPlanRespVO.Course courseVO = new LmsPortalPlanRespVO.Course()
                    .setCourseId(planCourse.getCourseId()).setRequired(planCourse.getRequired());
            MapUtils.findAndThen(courseMap, planCourse.getCourseId(), course -> courseVO.setCourseName(course.getName()));
            MapUtils.findAndThen(enrollmentMap, planCourse.getCourseId(), enrollment -> courseVO.setEnrollmentId(enrollment.getId())
                    .setStatus(enrollment.getStatus())
                    .setProgress(enrollment.getProgress()));
            return courseVO;
        });
    }

    private List<LmsPortalPlanRespVO.Schedule> buildPlanScheduleList(LmsPlanDO plan, LmsPlanUserDO planUser, List<LmsPlanScheduleDO> schedules,
                                                                     Map<Long, LmsPlanAttendanceDO> attendanceMap) {
        return convertList(schedules, schedule -> {
            LmsPlanAttendanceDO attendance = attendanceMap.get(schedule.getId());
            return BeanUtils.toBean(schedule, LmsPortalPlanRespVO.Schedule.class)
                    .setAttendanceStatus(attendance == null ? null : attendance.getStatus())
                    .setSignInOpen(attendanceService.isSignInAllowed(plan, planUser, schedule, attendance));
        });
    }

}
