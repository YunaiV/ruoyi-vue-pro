package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ExpressionRateLimiterKeyResolver;
import cn.iocoder.yudao.module.lms.controller.admin.cert.vo.certificate.LmsCertificateRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCourseRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.credit.LmsPortalCreditSummaryRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertificateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Year;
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

// TODO @AI：/portal/learn ？分拆下吧。按照小模块；
@Tag(name = "管理后台 - LMS 学习中心我的学习")
@RestController
@RequestMapping("/lms/portal")
@Validated
public class LmsPortalStudyController {

    /**
     * 签到的限流 Key，按场次、用户限流
     *
     * 不使用 UserRateLimiterKeyResolver：它的 Key 包含方法参数，每换一个口令都会重新计数，无法防止口令被穷举
     */
    // TODO @AI：不用静态枚举吧，直接使用就行了吧。
    private static final String SIGN_IN_RATE_LIMITER_KEY = "'lms-sign-in:' + #signInReqVO.scheduleId + ':' "
            + "+ T(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils).getLoginUserId()";

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsFavoriteService favoriteService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsPlanAttendanceService attendanceService;
    @Resource
    private LmsCertificateService certificateService;
    @Resource
    private LmsCreditRecordService creditRecordService;

    @Resource
    private AdminUserApi adminUserApi;

    // ========== 我的课程 ==========

    @GetMapping("/course/page")
    @Operation(summary = "获得我的课程分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-course:query')")
    public CommonResult<PageResult<LmsPortalMyCourseRespVO>> getMyCoursePage(@Valid LmsPortalMyCoursePageReqVO pageReqVO) {
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getMyEnrollmentPage(getLoginUserId(), pageReqVO);
        // 1. 查询课程、计划与收藏
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(pageResult.getList(), LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(pageResult.getList(), LmsEnrollmentDO::getPlanId));
        Set<Long> favoriteIds = favoriteService.getFavoriteCourseIds(getLoginUserId());
        // 2. 拼接数据
        return success(new PageResult<>(convertList(pageResult.getList(), enrollment -> {
            LmsPortalMyCourseRespVO respVO = BeanUtils.toBean(enrollment, LmsPortalMyCourseRespVO.class);
            respVO.setEnrollmentId(enrollment.getId());
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course -> {
                respVO.setCourseName(course.getName());
                respVO.setCoverUrl(course.getCoverUrl());
                respVO.setLessonCount(course.getLessonCount());
            });
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> respVO.setPlanName(plan.getName()));
            respVO.setFavorite(favoriteIds.contains(enrollment.getCourseId()));
            return respVO;
        }), pageResult.getTotal()));
    }

    // ========== 我的计划 ==========

    @GetMapping("/plan/page")
    @Operation(summary = "获得我的计划分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<PageResult<LmsPortalPlanRespVO>> getMyPlanPage(@Valid LmsPortalPlanPageReqVO pageReqVO) {
        Long userId = getLoginUserId();
        PageResult<LmsPlanUserDO> pageResult = planUserService.getMyPlanUserPage(userId, pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        // 1. 查询计划、课程、选课、排课与考勤
        Set<Long> planIds = convertSet(pageResult.getList(), LmsPlanUserDO::getPlanId);
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(planIds);
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseList(planIds);
        Map<Long, List<LmsPlanCourseDO>> planCourseMap = convertMultiMap(planCourses, LmsPlanCourseDO::getPlanId);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(planCourses, LmsPlanCourseDO::getCourseId));
        List<LmsEnrollmentDO> enrollments = enrollmentService.getPlanEnrollmentList(userId, planIds);
        Map<Long, List<LmsEnrollmentDO>> enrollmentMap = convertMultiMap(enrollments, LmsEnrollmentDO::getPlanId);
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleList(planIds);
        Map<Long, List<LmsPlanScheduleDO>> scheduleMap = convertMultiMap(schedules, LmsPlanScheduleDO::getPlanId);
        Map<Long, LmsPlanAttendanceDO> attendanceMap = attendanceService.getAttendanceMapByUserId(userId, planIds);

        // 2. 拼接数据
        return success(new PageResult<>(convertList(pageResult.getList(), planUser -> {
            LmsPlanDO plan = planMap.get(planUser.getPlanId());
            LmsPortalPlanRespVO respVO = BeanUtils.toBean(plan, LmsPortalPlanRespVO.class);
            respVO.setPlanId(plan.getId());
            respVO.setPlanStatus(plan.getStatus());
            respVO.setStatus(planUser.getStatus());
            respVO.setSource(planUser.getSource());
            respVO.setProgress(planUser.getProgress());
            respVO.setFinishTime(planUser.getFinishTime());
            respVO.setCourses(buildPlanCourseList(planCourseMap.get(plan.getId()), courseMap,
                    convertMap(enrollmentMap.get(plan.getId()), LmsEnrollmentDO::getCourseId)));
            respVO.setSchedules(buildPlanScheduleList(plan, planUser, scheduleMap.get(plan.getId()), attendanceMap));
            return respVO;
        }), pageResult.getTotal()));
    }

    @PostMapping("/plan/sign-in")
    @Operation(summary = "自助签到", description = "扫码与手工输入使用同一口令")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    @RateLimiter(time = 10, timeUnit = TimeUnit.MINUTES, count = 10, message = "签到过于频繁，请 10 分钟后再试",
            keyResolver = ExpressionRateLimiterKeyResolver.class, keyArg = SIGN_IN_RATE_LIMITER_KEY)
    public CommonResult<Boolean> signIn(@Valid @RequestBody LmsPortalSignInReqVO signInReqVO) {
        attendanceService.signIn(getLoginUserId(), signInReqVO);
        return success(true);
    }

    // ========== 我的证书 ==========

    @GetMapping("/cert/page")
    @Operation(summary = "获得我的证书分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-cert:query')")
    public CommonResult<PageResult<LmsCertificateRespVO>> getMyCertificatePage(@Valid PageParam pageParam) {
        PageResult<LmsCertificateDO> pageResult = certificateService.getMyCertificatePage(getLoginUserId(), pageParam);
        AdminUserRespDTO user = adminUserApi.getUser(getLoginUserId());
        // 只返回展示与打印所需的字段，不返回来源、部门、撤销原因等管理信息
        return success(new PageResult<>(convertList(pageResult.getList(), certificate -> new LmsCertificateRespVO()
                .setId(certificate.getId()).setUserName(user.getNickname())
                .setCourseTitle(certificate.getCourseTitle()).setPlanTitle(certificate.getPlanTitle())
                .setTemplateSnapshot(BeanUtils.toBean(certificate.getTemplateSnapshot(), LmsCertificateRespVO.TemplateSnapshot.class))
                .setVerifyCode(certificate.getVerifyCode())
                .setIssueTime(certificate.getIssueTime()).setExpireTime(certificate.getExpireTime())
                .setStatus(LmsCertificateService.getStatus(certificate))), pageResult.getTotal()));
    }

    // ========== 我的学分 ==========

    @GetMapping("/credit/get-summary")
    @Operation(summary = "获得我的年度学分与流水")
    @Parameter(name = "creditYear", description = "归属年度，为空时使用当前年度", example = "2026")
    @PreAuthorize("@ss.hasPermission('lms:portal-credit:query')")
    public CommonResult<LmsPortalCreditSummaryRespVO> getMyCreditSummary(
            @RequestParam(value = "creditYear", required = false) Integer creditYear) {
        // 1. 查询流水与课程
        Integer year = ObjUtil.defaultIfNull(creditYear, Year.now().getValue());
        List<LmsCreditRecordDO> records = creditRecordService.getCreditRecordList(getLoginUserId(), year);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(records, LmsCreditRecordDO::getCourseId));
        // 2. 拼接数据
        LmsPortalCreditSummaryRespVO respVO = new LmsPortalCreditSummaryRespVO();
        respVO.setCreditYear(year);
        respVO.setTotalCredit(records.stream().map(LmsCreditRecordDO::getCredit).reduce(BigDecimal.ZERO, BigDecimal::add));
        respVO.setRecords(BeanUtils.toBean(records, LmsCreditRecordRespVO.class, record ->
                MapUtils.findAndThen(courseMap, record.getCourseId(), course -> record.setCourseName(course.getName()))));
        return success(respVO);
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalPlanRespVO.Course> buildPlanCourseList(List<LmsPlanCourseDO> planCourses, Map<Long, LmsCourseDO> courseMap,
                                                                 Map<Long, LmsEnrollmentDO> enrollmentMap) {
        return convertList(planCourses, planCourse -> {
            LmsPortalPlanRespVO.Course courseVO = new LmsPortalPlanRespVO.Course();
            courseVO.setCourseId(planCourse.getCourseId());
            courseVO.setRequired(planCourse.getRequired());
            MapUtils.findAndThen(courseMap, planCourse.getCourseId(), course -> courseVO.setCourseName(course.getName()));
            MapUtils.findAndThen(enrollmentMap, planCourse.getCourseId(), enrollment -> {
                courseVO.setEnrollmentId(enrollment.getId());
                courseVO.setStatus(enrollment.getStatus());
                courseVO.setProgress(enrollment.getProgress());
            });
            return courseVO;
        });
    }

    private List<LmsPortalPlanRespVO.Schedule> buildPlanScheduleList(LmsPlanDO plan, LmsPlanUserDO planUser, List<LmsPlanScheduleDO> schedules,
                                                                     Map<Long, LmsPlanAttendanceDO> attendanceMap) {
        boolean training = LmsPlanStatusEnum.PUBLISHED.getStatus().equals(plan.getStatus())
                && LmsPlanUserStatusEnum.TRAINING.getStatus().equals(planUser.getStatus());
        return convertList(schedules, schedule -> {
            LmsPlanAttendanceDO attendance = attendanceMap.get(schedule.getId());
            LmsPortalPlanRespVO.Schedule scheduleVO = BeanUtils.toBean(schedule, LmsPortalPlanRespVO.Schedule.class);
            scheduleVO.setAttendanceStatus(attendance == null ? null : attendance.getStatus());
            scheduleVO.setSignInOpen(training && (attendance == null || attendance.getSignInTime() == null)
                    && attendanceService.isSignInOpen(schedule));
            return scheduleVO;
        });
    }

}
