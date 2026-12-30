package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ExpressionRateLimiterKeyResolver;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionMemberRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanDiscussionService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanNoticeService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心我的计划")
@RestController
@RequestMapping("/lms/portal/plan")
@Validated
public class LmsPortalPlanController {

    // TODO @AI：是不是丢进枚举？类似这种 agents md 看看呢？对了，目前还有个地方叫 learn。。。是不是 students？
    /**
     * 成员角色名称 - 负责人
     */
    private static final String ROLE_LABEL_OWNER = "负责人";
    /**
     * 成员角色名称 - 协作者/助教
     */
    private static final String ROLE_LABEL_ASSISTANT = "助教";
    /**
     * 成员角色名称 - 学员
     */
    private static final String ROLE_LABEL_STUDENT = "学员";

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
    @Resource
    private LmsPlanNoticeService planNoticeService;
    @Resource
    private LmsPlanDiscussionService discussionService;

    @Resource
    private AdminUserApi adminUserApi;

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

    @GetMapping("/notice-page")
    @Operation(summary = "查询计划公告分页", description = "仅计划的有效学员可查看")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<PageResult<LmsPlanNoticeRespVO>> getPlanNoticePage(@Valid LmsPlanNoticePageReqVO pageReqVO) {
        PageResult<LmsPlanNoticeDO> pageResult = planNoticeService.getPortalPlanNoticePage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildPlanNoticeList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/discussion-page")
    @Operation(summary = "查询班级讨论主题分页", description = "仅计划的有效学员可查看，只返回未隐藏的主题")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<PageResult<LmsPlanDiscussionRespVO>> getDiscussionPage(@Valid LmsPlanDiscussionPageReqVO pageReqVO) {
        PageResult<LmsPlanDiscussionDO> pageResult = discussionService.getTopicPage(pageReqVO, true, getLoginUserId());
        return success(new PageResult<>(buildDiscussionList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/discussion-reply-list")
    @Operation(summary = "查询班级讨论主题的回复列表", description = "只返回未隐藏的回复")
    @Parameter(name = "topicId", description = "讨论主题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<List<LmsPlanDiscussionRespVO>> getDiscussionReplyList(@RequestParam("topicId") Long topicId) {
        List<LmsPlanDiscussionDO> list = discussionService.getReplyList(topicId, true, getLoginUserId());
        return success(buildDiscussionList(list));
    }

    @GetMapping("/discussion-member-list")
    @Operation(summary = "查询班级讨论可提及的成员列表")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<List<LmsPlanDiscussionMemberRespVO>> getDiscussionMemberList(@RequestParam("planId") Long planId) {
        List<Long> userIds = discussionService.getMentionableMemberUserIds(planId, true, getLoginUserId());
        return success(buildMemberList(planId, userIds));
    }

    @PostMapping("/create-discussion")
    @Operation(summary = "发布班级讨论主题或回复")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<Long> createDiscussion(@Valid @RequestBody LmsPlanDiscussionCreateReqVO createReqVO) {
        return success(discussionService.createDiscussion(createReqVO, true, getLoginUserId()));
    }

    @DeleteMapping("/delete-discussion")
    @Operation(summary = "删除本人发布的班级讨论", description = "删除主题时，一并删除其下的回复")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-plan:query')")
    public CommonResult<Boolean> deleteDiscussion(@RequestParam("id") Long id) {
        discussionService.deleteDiscussion(id, true, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPlanNoticeRespVO> buildPlanNoticeList(List<LmsPlanNoticeDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询发布人
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, LmsPlanNoticeDO::getPublisherUserId));
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanNoticeRespVO.class, notice ->
                MapUtils.findAndThen(userMap, notice.getPublisherUserId(), user -> notice.setPublisherUserNickname(user.getNickname())));
    }

    private List<LmsPlanDiscussionRespVO> buildDiscussionList(List<LmsPlanDiscussionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询发布人与提及的用户
        Set<Long> userIds = convertSet(list, LmsPlanDiscussionDO::getUserId);
        userIds.addAll(convertSetByFlatMap(list, discussion -> CollUtil.emptyIfNull(discussion.getMentionUserIds()).stream()));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanDiscussionRespVO.class, respVO -> {
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setNickname(user.getNickname())
                    .setAvatar(user.getAvatar()));
            respVO.setMentionUserNicknames(convertList(respVO.getMentionUserIds(), mentionUserId -> {
                AdminUserRespDTO user = userMap.get(mentionUserId);
                return user != null ? user.getNickname() : "";
            }));
        });
    }

    private List<LmsPlanDiscussionMemberRespVO> buildMemberList(Long planId, List<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        // 1. 查询计划与用户
        LmsPlanDO plan = planService.getPlan(planId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        // 2. 拼接数据
        return convertList(userIds, userId -> {
            LmsPlanDiscussionMemberRespVO memberVO = new LmsPlanDiscussionMemberRespVO().setUserId(userId)
                    .setRoleLabel(getMemberRoleLabel(plan, userId));
            MapUtils.findAndThen(userMap, userId, user -> memberVO.setNickname(user.getNickname()));
            return memberVO;
        });
    }

    private static String getMemberRoleLabel(LmsPlanDO plan, Long userId) {
        if (ObjUtil.equal(plan.getOwnerUserId(), userId)) {
            return ROLE_LABEL_OWNER;
        }
        if (CollUtil.contains(plan.getAssistantUserIds(), userId)) {
            return ROLE_LABEL_ASSISTANT;
        }
        return ROLE_LABEL_STUDENT;
    }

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
