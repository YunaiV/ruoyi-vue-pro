package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.home.LmsPortalHomeSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getSumValue;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心首页")
@RestController
@RequestMapping("/lms/portal/home")
@Validated
public class LmsPortalHomeController {

    /**
     * 学习中课程的展示数量
     */
    private static final int LEARNING_COURSE_SIZE = 6;
    /**
     * 近期排课的展示数量
     */
    private static final int UPCOMING_SCHEDULE_SIZE = 6;
    /**
     * 近期排课的天数
     */
    private static final int UPCOMING_SCHEDULE_DAYS = 14;
    /**
     * 学习热力图的天数，包含今天
     */
    private static final int HEATMAP_DAYS = 90;

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsCreditRecordService creditRecordService;
    @Resource
    private LmsCertificateService certificateService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsPlanAttendanceService attendanceService;

    @GetMapping("/get-summary")
    @Operation(summary = "查询学习中心首页汇总")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-home:query', 'lms:portal-course:query', 'lms:portal-plan:query', 'lms:portal-catalog:query')")
    public CommonResult<LmsPortalHomeSummaryRespVO> getHomeSummary() {
        return success(buildHomeSummary(getLoginUserId(), LocalDateTime.now()));
    }

    // ========== VO 拼装 ==========

    private LmsPortalHomeSummaryRespVO buildHomeSummary(Long userId, LocalDateTime now) {
        // 1. 查询学习总览、年度学分、有效证书与近期学习活跃
        LmsEnrollmentUserSummaryRespBO summary = enrollmentService.getEnrollmentUserSummary(userId);
        List<LmsCreditRecordDO> creditRecords = creditRecordService.getCreditRecordListByUserIdAndCreditYear(userId, now.getYear());
        BigDecimal yearCredit = getSumValue(creditRecords, LmsCreditRecordDO::getCredit, BigDecimal::add, BigDecimal.ZERO);
        Long certificateCount = certificateService.getValidCertificateCountByUserId(userId);
        LocalDate today = now.toLocalDate();
        Map<LocalDate, Integer> activityMap = learnService.getDailyActivityCountMapByUserId(userId,
                today.minusDays(HEATMAP_DAYS - 1).atStartOfDay());

        // 2. 拼接核心指标、学习中课程、近期排课与热力图
        List<LmsPortalHomeSummaryRespVO.CourseCard> learningCourses = buildLearningCourseList(userId);
        List<LmsPortalHomeSummaryRespVO.DailyActivity> activities = convertList(activityMap.entrySet(), entry ->
                new LmsPortalHomeSummaryRespVO.DailyActivity().setDate(entry.getKey()).setCount(entry.getValue()));
        activities.sort(Comparator.comparing(LmsPortalHomeSummaryRespVO.DailyActivity::getDate));
        return new LmsPortalHomeSummaryRespVO()
                .setLearningCourseCount(summary.getTotalCourseCount() - summary.getFinishedCourseCount())
                .setFinishedCourseCount(summary.getFinishedCourseCount())
                .setTotalEffectiveDuration(summary.getTotalEffectiveDuration())
                .setYearCredit(yearCredit).setCertificateCount(certificateCount)
                .setStreakDays(calculateStreakDays(activityMap, today))
                .setResumeCourse(CollUtil.getFirst(learningCourses)).setLearningCourses(learningCourses)
                .setUpcomingSchedules(buildUpcomingScheduleList(userId, now))
                .setActivityHeatmap(activities);
    }

    /**
     * 构建学习中的课程卡片
     *
     * @param userId 学员用户编号
     * @return 前 {@link #LEARNING_COURSE_SIZE} 门未完成课程，按最近学习时间倒序
     */
    private List<LmsPortalHomeSummaryRespVO.CourseCard> buildLearningCourseList(Long userId) {
        // 1. 查询未完成的选课，以及课程、计划与最近学习课时
        List<LmsEnrollmentDO> enrollments = enrollmentService.getActiveUnfinishedListByUserId(userId, LEARNING_COURSE_SIZE);
        if (CollUtil.isEmpty(enrollments)) {
            return Collections.emptyList();
        }
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(enrollments, LmsEnrollmentDO::getCourseId));
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(enrollments, LmsEnrollmentDO::getPlanId));
        Map<Long, LmsCourseLessonDO> lessonMap = courseLessonService.getLessonMap(convertSet(enrollments, LmsEnrollmentDO::getLastLessonId));

        // 2. 拼接课程卡片
        return convertList(enrollments, enrollment -> {
            LmsPortalHomeSummaryRespVO.CourseCard card = new LmsPortalHomeSummaryRespVO.CourseCard()
                    .setEnrollmentId(enrollment.getId()).setCourseId(enrollment.getCourseId())
                    .setPlanId(enrollment.getPlanId()).setStatus(enrollment.getStatus())
                    .setProgress(enrollment.getProgress()).setFinishedLessonCount(enrollment.getFinishedLessonCount())
                    .setLastLessonId(enrollment.getLastLessonId()).setLastStudyTime(enrollment.getLastStudyTime());
            MapUtils.findAndThen(courseMap, enrollment.getCourseId(), course -> card.setCourseName(course.getName())
                    .setCoverUrl(course.getCoverUrl()).setLessonCount(course.getLessonCount()));
            MapUtils.findAndThen(planMap, enrollment.getPlanId(), plan -> card.setPlanName(plan.getName()));
            MapUtils.findAndThen(lessonMap, enrollment.getLastLessonId(), lesson -> card.setLastLessonName(lesson.getName()));
            return card;
        });
    }

    /**
     * 构建近期排课：参加的进行中计划内，{@link #UPCOMING_SCHEDULE_DAYS} 天内开始且尚未结束的正常排课
     *
     * @param userId 学员用户编号
     * @param now    当前时间
     * @return 前 {@link #UPCOMING_SCHEDULE_SIZE} 个排课，按开始时间升序
     */
    private List<LmsPortalHomeSummaryRespVO.ScheduleItem> buildUpcomingScheduleList(Long userId, LocalDateTime now) {
        // 1.1 查询参加的进行中计划
        List<LmsPlanUserDO> planUsers = planUserService.getActivePlanUserListByUserId(userId);
        if (CollUtil.isEmpty(planUsers)) {
            return Collections.emptyList();
        }
        Map<Long, LmsPlanDO> planMap = planService.getPlanMap(convertSet(planUsers, LmsPlanUserDO::getPlanId));
        Set<Long> planIds = convertSet(filterList(planMap.values(),
                plan -> LmsPlanStatusEnum.PUBLISHED.getStatus().equals(plan.getStatus())), LmsPlanDO::getId);
        if (CollUtil.isEmpty(planIds)) {
            return Collections.emptyList();
        }
        // 1.2 查询近期尚未结束的正常排课
        LocalDateTime endTime = now.plusDays(UPCOMING_SCHEDULE_DAYS);
        List<LmsPlanScheduleDO> schedules = filterList(scheduleService.getScheduleListByPlanIds(planIds), schedule ->
                LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus())
                        && !schedule.getEndTime().isBefore(now) && !schedule.getStartTime().isAfter(endTime));
        if (CollUtil.isEmpty(schedules)) {
            return Collections.emptyList();
        }
        schedules.sort(Comparator.comparing(LmsPlanScheduleDO::getStartTime).thenComparing(LmsPlanScheduleDO::getId));
        schedules = CollUtil.sub(schedules, 0, UPCOMING_SCHEDULE_SIZE);
        // 1.3 查询计划学员与本人考勤
        Map<Long, LmsPlanUserDO> planUserMap = convertMap(planUsers, LmsPlanUserDO::getPlanId);
        Map<Long, LmsPlanAttendanceDO> attendanceMap = attendanceService.getAttendanceMapByUserId(userId, planIds);

        // 2. 拼接排课、考勤状态与签到开关
        return convertList(schedules, schedule -> {
            LmsPlanDO plan = planMap.get(schedule.getPlanId());
            LmsPlanAttendanceDO attendance = attendanceMap.get(schedule.getId());
            return new LmsPortalHomeSummaryRespVO.ScheduleItem()
                    .setScheduleId(schedule.getId()).setPlanId(schedule.getPlanId()).setPlanName(plan.getName())
                    .setTitle(schedule.getTitle()).setType(schedule.getType())
                    .setStartTime(schedule.getStartTime()).setEndTime(schedule.getEndTime())
                    .setLocation(schedule.getLocation()).setLiveUrl(schedule.getJoinUrl())
                    .setAttendanceStatus(attendance == null ? null : attendance.getStatus())
                    .setSignInOpen(attendanceService.isSignInAllowed(plan, planUserMap.get(schedule.getPlanId()),
                            schedule, attendance));
        });
    }

    /**
     * 计算连续学习天数：今天已学习时从今天往前统计，否则从昨天往前统计
     *
     * @param activityMap 学习活跃 Map，KEY 为日期
     * @param today       今天
     * @return 连续学习天数
     */
    private static int calculateStreakDays(Map<LocalDate, Integer> activityMap, LocalDate today) {
        LocalDate date = activityMap.containsKey(today) ? today : today.minusDays(1);
        int streakDays = 0;
        while (activityMap.containsKey(date)) {
            streakDays++;
            date = date.minusDays(1);
        }
        return streakDays;
    }

}
