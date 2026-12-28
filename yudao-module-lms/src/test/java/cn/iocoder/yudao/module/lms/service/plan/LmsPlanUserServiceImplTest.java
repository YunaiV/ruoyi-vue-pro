package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserUrgeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanUserServiceImpl.class, LmsPlanServiceImpl.class, LmsEnrollmentServiceImpl.class})
public class LmsPlanUserServiceImplTest extends BaseDbUnitTest {

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long DEPT_ID = 10L;

    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsCourseMapper courseMapper;

    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsPlanAttendanceService planAttendanceService;
    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private LmsCourseLessonService courseLessonService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsCertificateService certificateService;
    @MockitoBean
    private LmsLearnService learnService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @BeforeEach
    public void setUp() {
        // mock 方法
        AdminUserRespDTO student = buildUser(STUDENT_ID);
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(student);
        when(adminUserApi.validateUser(eq(OTHER_STUDENT_ID))).thenReturn(buildUser(OTHER_STUDENT_ID));
        when(adminUserApi.getUserList(eq(Collections.singleton(STUDENT_ID)))).thenReturn(Collections.singletonList(student));
    }

    @Test
    public void testEnrollPlan_fullRollback() {
        // 准备：名额只有 1 个
        LmsCourseDO course = createCourse();
        LmsPlanDO plan = createSelfPlan(1);
        createPlanCourse(plan.getId(), course.getId(), true, 0);

        // 第一人报名成功
        planUserService.enrollPlan(STUDENT_ID, plan.getId());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        assertServiceException(() -> planUserService.enrollPlan(STUDENT_ID, plan.getId()), PLAN_USER_ALREADY_JOINED);

        // 第二人名额不足，名单与选课整体回滚
        assertServiceException(() -> planUserService.enrollPlan(OTHER_STUDENT_ID, plan.getId()), PLAN_FULL);
        assertNull(getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        assertTrue(enrollmentMapper.selectListByUserIdAndPlanId(OTHER_STUDENT_ID, plan.getId()).isEmpty());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_denied() {
        // 仅指派、草稿的计划不开放报名
        assertServiceException(() -> planUserService.enrollPlan(STUDENT_ID, createPlan(LmsPlanStatusEnum.PUBLISHED).getId()),
                PORTAL_PLAN_NOT_OPEN);
        // 报名已截止
        LmsPlanDO ended = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode())
                .setEnrollEndTime(LocalDateTime.now().minusHours(1)));
        assertServiceException(() -> planUserService.enrollPlan(STUDENT_ID, ended.getId()), PORTAL_PLAN_ENROLL_ENDED);
        // 不在部门范围内
        LmsPlanDO dept = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.DEPT.getType()).setScopeIds(Collections.singletonList(99L))
                .setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
        assertServiceException(() -> planUserService.enrollPlan(STUDENT_ID, dept.getId()), PORTAL_PLAN_OUT_OF_SCOPE);
    }

    @Test
    public void testQuitPlan_andRejoin() {
        LmsCourseDO course = createCourse();
        LmsPlanDO plan = createSelfPlan(0);
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        planUserService.enrollPlan(STUDENT_ID, plan.getId());

        // 退班：释放名额，未完成的选课退课
        planUserService.quitPlan(STUDENT_ID, plan.getId());
        assertEquals(LmsPlanUserStatusEnum.QUIT.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(0, planMapper.selectById(plan.getId()).getEnrolledCount());
        assertEquals(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus(),
                enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId()).get(0).getStatus());

        // 再次报名：原行复活，不新增记录
        planUserService.enrollPlan(STUDENT_ID, plan.getId());
        assertEquals(1, planUserMapper.selectCount());
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), enrollments.get(0).getStatus());
    }

    @Test
    public void testQuitPlan_assignedDenied() {
        // 被指派的学员不能自助退班
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);

        assertServiceException(() -> planUserService.quitPlan(STUDENT_ID, plan.getId()), PORTAL_PLAN_CANNOT_QUIT);
    }

    @Test
    public void testAssignPlanUsers() {
        // 进行中的计划，指派后直接入班，展开选课并占用名额
        LmsCourseDO course = createCourse();
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        assertEquals(1, planUserService.assignPlanUsers(buildAssignReqVO(plan)));
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(1, enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId()).size());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        // 已在班的学员不重复入班
        assertEquals(0, planUserService.assignPlanUsers(buildAssignReqVO(plan)));

        // 草稿、已结束的计划不能指派
        LmsPlanDO draft = createPlan(LmsPlanStatusEnum.DRAFT);
        assertServiceException(() -> planUserService.assignPlanUsers(buildAssignReqVO(draft)),
                PLAN_STATUS_NOT_PUBLISHED);
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        assertServiceException(() -> planUserService.assignPlanUsers(buildAssignReqVO(finished)),
                PLAN_STATUS_NOT_PUBLISHED);
    }

    @Test
    public void testRecalculatePlan() {
        // mock 数据：两名在训学员，一人完成必修课程，一人未完成
        LmsCourseDO course = createCourse();
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), plan.getId());
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(OTHER_STUDENT_ID, course.getId(), plan.getId());

        // 调用
        planUserService.recalculatePlan(plan.getId());
        // 断言：只有达标的学员结业并发证
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        verify(certificateService).issuePlanCertificate(any());
        // 断言：排课与考勤按计划批量查询，不逐个学员查询
        verify(planScheduleService).getScheduleList(any());
        verify(planAttendanceService).getAttendanceListByPlanIdAndUserIds(eq(plan.getId()), any());
    }

    @Test
    public void testUrgePlanUsers() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        // 准备参数
        LmsPlanUserUrgeReqVO reqVO = new LmsPlanUserUrgeReqVO();
        reqVO.setPlanId(plan.getId());

        // 调用，并断言：首次催学成功
        assertEquals(1, planUserService.urgePlanUsers(reqVO));
        // 调用，并断言异常：24 小时内不允许重复催学，也不再发送站内信
        assertServiceException(() -> planUserService.urgePlanUsers(reqVO), PLAN_USER_REMIND_TOO_OFTEN);
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testWithdrawEnrollment_planDenied() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), plan.getId());

        assertServiceException(() -> enrollmentService.withdrawEnrollment(enrollment.getId()),
                ENROLLMENT_PLAN_CANNOT_WITHDRAW);
    }

    private LmsPlanDO createSelfPlan(Integer maxCount) {
        return createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setMaxCount(maxCount)
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        return createPlan(new LmsPlanDO().setStatus(status.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()));
    }

    private LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        planMapper.insert(plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7)));
        return plan;
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private void createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        planCourseMapper.insert(new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort));
    }

    private void createPlanUser(Long planId, Long userId, LmsPlanUserStatusEnum status) {
        planUserMapper.insert(new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now()));
    }

    private LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(DEPT_ID).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private Integer getPlanUserStatus(Long planId, Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        return planUser == null ? null : planUser.getStatus();
    }

    private static AdminUserRespDTO buildUser(Long id) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        user.setDeptId(DEPT_ID);
        return user;
    }

    private static LmsPlanUserAssignReqVO buildAssignReqVO(LmsPlanDO plan) {
        LmsPlanUserAssignReqVO reqVO = new LmsPlanUserAssignReqVO();
        reqVO.setPlanId(plan.getId());
        reqVO.setUserIds(Collections.singletonList(STUDENT_ID));
        return reqVO;
    }

}
