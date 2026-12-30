package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserQuitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserUrgeReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanUserServiceImpl.class, LmsPlanServiceImpl.class, LmsEnrollmentServiceImpl.class})
public class LmsPlanUserServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 学员所在的部门编号
     */
    private static final Long DEPT_ID = 10L;
    /**
     * 另一部门编号
     */
    private static final Long OTHER_DEPT_ID = 99L;

    @Resource
    private LmsPlanUserServiceImpl planUserService;

    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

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
        when(adminUserApi.getUserList(eq(Collections.singletonList(STUDENT_ID)))).thenReturn(Collections.singletonList(student));
    }

    @Test
    public void testEnrollPlan_success() {
        // mock 数据
        LmsPlanDO plan = createSelfPlan(1, 0);
        Long courseId = createPlanCourse(plan.getId()).getCourseId();

        // 调用
        planUserService.enrollPlan(plan.getId(), STUDENT_ID);
        // 断言：学员入班，并占用名额
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(plan.getId(), STUDENT_ID);
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), planUser.getStatus());
        assertEquals(LmsPlanUserSourceEnum.SELF.getSource(), planUser.getSource());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        // 断言：展开选课
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(courseId, enrollments.get(0).getCourseId());
    }

    @Test
    public void testEnrollPlan_rejoin() {
        // mock 数据：学员已退班，选课已退课
        LmsPlanDO plan = createSelfPlan(0, 0);
        Long courseId = createPlanCourse(plan.getId()).getCourseId();
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.SELF, LmsPlanUserStatusEnum.QUIT).getId();
        Long enrollmentId = createEnrollment(STUDENT_ID, courseId, plan.getId(), LmsEnrollmentStatusEnum.WITHDRAWN).getId();

        // 调用
        planUserService.enrollPlan(plan.getId(), STUDENT_ID);
        // 断言：名单与选课的原行复活，不新增记录
        assertEquals(1, planUserMapper.selectCount());
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), planUserMapper.selectById(planUserId).getStatus());
        assertEquals(1, enrollmentMapper.selectCount());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), enrollmentMapper.selectById(enrollmentId).getStatus());
        // 断言：重新占用名额
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_alreadyJoined() {
        // mock 数据
        LmsPlanDO plan = createSelfPlan(0, 1);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.SELF, LmsPlanUserStatusEnum.TRAINING);

        // 调用，并断言异常
        assertServiceException(() -> planUserService.enrollPlan(plan.getId(), STUDENT_ID), PLAN_USER_ALREADY_JOINED);
        // 断言：名单与名额未变
        assertEquals(1, planUserMapper.selectCount());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_full() {
        // mock 数据：名额只有 1 个，且已被占用
        LmsPlanDO plan = createSelfPlan(1, 1);
        createPlanCourse(plan.getId());
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.SELF, LmsPlanUserStatusEnum.TRAINING);

        // 调用，并断言异常
        assertServiceException(() -> planUserService.enrollPlan(plan.getId(), OTHER_STUDENT_ID), PLAN_FULL);
        // 断言：名单、选课与名额整体回滚
        assertNull(getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        assertTrue(enrollmentMapper.selectListByUserIdAndPlanId(OTHER_STUDENT_ID, plan.getId()).isEmpty());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_notOpen() {
        // mock 数据：仅指派的计划、草稿的计划
        LmsPlanDO assignPlan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsPlanDO draftPlan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> planUserService.enrollPlan(assignPlan.getId(), STUDENT_ID), PORTAL_PLAN_NOT_OPEN);
        assertServiceException(() -> planUserService.enrollPlan(draftPlan.getId(), STUDENT_ID), PORTAL_PLAN_NOT_OPEN);
        // 断言：没有入班
        assertEquals(0, planUserMapper.selectCount());
    }

    @Test
    public void testEnrollPlan_ended() {
        // mock 数据：报名已截止
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode())
                .setEnrollEndTime(LocalDateTime.now().minusHours(1)));

        // 调用，并断言异常
        assertServiceException(() -> planUserService.enrollPlan(plan.getId(), STUDENT_ID), PORTAL_PLAN_ENROLL_ENDED);
        // 断言：没有入班
        assertEquals(0, planUserMapper.selectCount());
    }

    @Test
    public void testEnrollPlan_lateEnrollDenied() {
        // mock 数据：已开班，报名截止时间未到，但不允许延迟报名
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode())
                .setEnrollEndTime(LocalDateTime.now().plusDays(1)).setAllowLateEnroll(false));

        // 调用，并断言异常：报名截止到开班时间
        assertServiceException(() -> planUserService.enrollPlan(plan.getId(), STUDENT_ID), PORTAL_PLAN_ENROLL_ENDED);
        // 断言：没有入班，也没有占用名额
        assertEquals(0, planUserMapper.selectCount());
        assertEquals(0, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_lateEnrollAllowed() {
        // mock 数据：已开班，报名截止时间未到，允许延迟报名
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode())
                .setEnrollEndTime(LocalDateTime.now().plusDays(1)).setAllowLateEnroll(true));

        // 调用
        planUserService.enrollPlan(plan.getId(), STUDENT_ID);
        // 断言：开班后仍可报名入班
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(plan.getId(), STUDENT_ID);
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), planUser.getStatus());
        assertEquals(LmsPlanUserSourceEnum.SELF.getSource(), planUser.getSource());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testEnrollPlan_outOfScope() {
        // mock 数据：学员不在部门范围内
        LmsPlanDO plan = createDeptPlan(OTHER_DEPT_ID);

        // 调用，并断言异常
        assertServiceException(() -> planUserService.enrollPlan(plan.getId(), STUDENT_ID), PORTAL_PLAN_OUT_OF_SCOPE);
        // 断言：没有入班
        assertEquals(0, planUserMapper.selectCount());
    }

    @Test
    public void testQuitPlan_success() {
        // mock 数据：自主报名的在训学员
        LmsPlanDO plan = createSelfPlan(0, 1);
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.SELF, LmsPlanUserStatusEnum.TRAINING).getId();
        Long enrollmentId = createEnrollment(STUDENT_ID, randomLongId(), plan.getId(), LmsEnrollmentStatusEnum.NOT_STARTED).getId();

        // 调用
        planUserService.quitPlan(plan.getId(), STUDENT_ID);
        // 断言：学员退班，并释放名额
        LmsPlanUserDO planUser = planUserMapper.selectById(planUserId);
        assertEquals(LmsPlanUserStatusEnum.QUIT.getStatus(), planUser.getStatus());
        assertNotNull(planUser.getQuitTime());
        assertEquals(0, planMapper.selectById(plan.getId()).getEnrolledCount());
        // 断言：未完成的选课退课
        assertEquals(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus(), enrollmentMapper.selectById(enrollmentId).getStatus());
    }

    @Test
    public void testQuitPlan_assigned() {
        // mock 数据：被指派的学员
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);

        // 调用，并断言异常
        assertServiceException(() -> planUserService.quitPlan(plan.getId(), STUDENT_ID), PORTAL_PLAN_CANNOT_QUIT);
        // 断言：学员仍在训
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
    }

    @Test
    public void testQuitPlanUser_success() {
        // mock 数据：被指派的两名学员
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setEnrolledCount(2)
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()));
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        // 准备参数
        LmsPlanUserQuitReqVO reqVO = new LmsPlanUserQuitReqVO().setId(planUserId).setReason("岗位调整");

        // 调用
        planUserService.quitPlanUser(reqVO);
        // 断言：学员退班，并释放名额
        LmsPlanUserDO planUser = planUserMapper.selectById(planUserId);
        assertEquals(LmsPlanUserStatusEnum.QUIT.getStatus(), planUser.getStatus());
        assertEquals("岗位调整", planUser.getQuitReason());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        // 断言：其他学员不受影响
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
    }

    @Test
    public void testQuitPlanUser_passed() {
        // mock 数据：学员已结业
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.PASSED).getId();
        // 准备参数
        LmsPlanUserQuitReqVO reqVO = new LmsPlanUserQuitReqVO().setId(planUserId).setReason("岗位调整");

        // 调用，并断言异常
        assertServiceException(() -> planUserService.quitPlanUser(reqVO), PLAN_USER_CANNOT_QUIT);
        // 断言：学员仍为已结业
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), planUserMapper.selectById(planUserId).getStatus());
    }

    @Test
    public void testAssignPlanUsers_success() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanCourse(plan.getId());
        // 准备参数
        LmsPlanUserAssignReqVO reqVO = buildAssignReqVO(plan.getId());

        // 调用
        Integer count = planUserService.assignPlanUsers(reqVO);
        // 断言：直接入班，展开选课并占用名额
        assertEquals(1, count);
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(1, enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId()).size());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        verify(adminUserApi).validateUserList(eq(reqVO.getUserIds()));
    }

    @Test
    public void testAssignPlanUsers_repeat() {
        // mock 数据：学员已在班
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        // 准备参数
        LmsPlanUserAssignReqVO reqVO = buildAssignReqVO(plan.getId());

        // 调用
        Integer count = planUserService.assignPlanUsers(reqVO);
        // 断言：不重复入班，也不占用名额
        assertEquals(0, count);
        assertEquals(1, planUserMapper.selectCount());
        assertEquals(0, planMapper.selectById(plan.getId()).getEnrolledCount());
    }

    @Test
    public void testAssignPlanUsers_notPublished() {
        // mock 数据
        LmsPlanDO draft = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);

        // 调用，并断言异常：草稿、已结束的计划不能指派
        assertServiceException(() -> planUserService.assignPlanUsers(buildAssignReqVO(draft.getId())), PLAN_STATUS_NOT_PUBLISHED);
        assertServiceException(() -> planUserService.assignPlanUsers(buildAssignReqVO(finished.getId())), PLAN_STATUS_NOT_PUBLISHED);
        // 断言：没有入班
        assertEquals(0, planUserMapper.selectCount());
    }

    @Test
    public void testRecalculatePlan() {
        // mock 数据：两名在训学员，一人完成必修课程，一人未完成
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long courseId = createPlanCourse(plan.getId()).getCourseId();
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        createEnrollment(STUDENT_ID, courseId, plan.getId(), LmsEnrollmentStatusEnum.FINISHED);
        createEnrollment(OTHER_STUDENT_ID, courseId, plan.getId(), LmsEnrollmentStatusEnum.NOT_STARTED);

        // 调用
        planUserService.recalculatePlan(plan.getId());
        // 断言：只有达标的学员结业并发证
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        verify(certificateService).issuePlanCertificate(eq(planUserId));
        // 断言：排课与考勤按计划批量查询，不逐个学员查询
        verify(planScheduleService).getScheduleListByPlanIds(eq(Collections.singleton(plan.getId())));
        verify(planAttendanceService).getAttendanceListByPlanIdAndUserIds(eq(plan.getId()),
                eq(new HashSet<>(Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID))));
    }

    @Test
    public void testRecalculatePlan_scheduleNotAttended() {
        // mock 数据：学员已完成必修课程
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long courseId = createPlanCourse(plan.getId()).getCourseId();
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        Long enrollmentId = createEnrollment(STUDENT_ID, courseId, plan.getId(), LmsEnrollmentStatusEnum.FINISHED).getId();
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollmentId).setProgress(new BigDecimal("100")));
        // mock 方法：必到场次没有考勤
        LmsPlanScheduleDO schedule = new LmsPlanScheduleDO().setId(randomLongId()).setPlanId(plan.getId())
                .setRequired(true).setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        when(planScheduleService.getScheduleListByPlanIds(eq(Collections.singleton(plan.getId()))))
                .thenReturn(Collections.singletonList(schedule));

        // 调用
        planUserService.recalculatePlan(plan.getId());
        // 断言：学员仍在训，进度不显示 100，也不发证
        LmsPlanUserDO planUser = planUserMapper.selectById(planUserId);
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), planUser.getStatus());
        assertEquals(99, planUser.getProgress());
        assertNull(planUser.getFinishTime());
        verify(certificateService, never()).issuePlanCertificate(any());
    }

    @Test
    public void testUrgePlanUsers_success() {
        // mock 数据：一人未催学过，一人 1 小时前催学过
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        Long otherPlanUserId = createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        updateLastRemindTime(otherPlanUserId, LocalDateTime.now().minusHours(1));
        // 准备参数
        LmsPlanUserUrgeReqVO reqVO = new LmsPlanUserUrgeReqVO().setPlanId(plan.getId());

        // 调用
        Integer count = planUserService.urgePlanUsers(reqVO);
        // 断言：只催学超过间隔的学员
        assertEquals(1, count);
        assertNotNull(planUserMapper.selectById(planUserId).getLastRemindTime());
        verify(notifyMessageSendApi).validateNotifyTemplateEnabled(eq(LmsNotifyTemplateConstants.PLAN_URGE));
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(message -> STUDENT_ID.equals(message.getUserId())));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(message -> OTHER_STUDENT_ID.equals(message.getUserId())));
    }

    @Test
    public void testUrgePlanUsers_tooOften() {
        // mock 数据：1 小时前催学过
        LocalDateTime lastRemindTime = LocalDateTime.now().withNano(0).minusHours(1);
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        updateLastRemindTime(planUserId, lastRemindTime);
        // 准备参数
        LmsPlanUserUrgeReqVO reqVO = new LmsPlanUserUrgeReqVO().setPlanId(plan.getId());

        // 调用，并断言异常
        assertServiceException(() -> planUserService.urgePlanUsers(reqVO), PLAN_USER_REMIND_TOO_OFTEN);
        // 断言：催学时间未变，也不发送站内信
        assertEquals(lastRemindTime, planUserMapper.selectById(planUserId).getLastRemindTime());
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(message -> STUDENT_ID.equals(message.getUserId())));
    }

    @Test
    public void testUrgePlanUsers_failed() {
        // mock 数据：2 天前催学过
        LocalDateTime lastRemindTime = LocalDateTime.now().withNano(0).minusDays(2);
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        Long planUserId = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING).getId();
        updateLastRemindTime(planUserId, lastRemindTime);
        // 准备参数
        LmsPlanUserUrgeReqVO reqVO = new LmsPlanUserUrgeReqVO().setPlanId(plan.getId());
        // mock 方法：站内信发送失败
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenThrow(new IllegalStateException("发送失败"));

        // 调用，并断言异常
        assertServiceException(() -> planUserService.urgePlanUsers(reqVO), PLAN_USER_URGE_FAILED);
        // 断言：恢复原催学时间，不占用催学间隔
        assertEquals(lastRemindTime, planUserMapper.selectById(planUserId).getLastRemindTime());
    }

    @Test
    public void testSendPlanPublishNotice() {
        // mock 数据：两名在训学员，一名已退班学员
        Long quitUserId = 102L;
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), quitUserId, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.QUIT);
        // mock 方法：第一名学员发送失败
        when(notifyMessageSendApi.sendSingleMessageToAdmin(argThat(message -> STUDENT_ID.equals(message.getUserId()))))
                .thenThrow(new IllegalStateException("发送失败"));

        // 调用
        planUserService.sendPlanPublishNotice(plan);
        // 断言：单人失败不中断，仍通知其余在训学员
        String startTime = LocalDateTimeUtil.formatNormal(plan.getStartTime());
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(message -> STUDENT_ID.equals(message.getUserId())
                && LmsNotifyTemplateConstants.PLAN_PUBLISH.equals(message.getTemplateCode())
                && plan.getName().equals(message.getTemplateParams().get("planName"))
                && startTime.equals(message.getTemplateParams().get("startTime"))));
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(message -> OTHER_STUDENT_ID.equals(message.getUserId())
                && LmsNotifyTemplateConstants.PLAN_PUBLISH.equals(message.getTemplateCode())
                && plan.getName().equals(message.getTemplateParams().get("planName"))
                && startTime.equals(message.getTemplateParams().get("startTime"))));
        // 断言：不通知已退班学员
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(message -> quitUserId.equals(message.getUserId())));
    }

    @Test
    public void testSendPlanStartRemindNotice() {
        // mock 数据：一名在训学员，一名已退班学员
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserSourceEnum.ASSIGN, LmsPlanUserStatusEnum.QUIT);

        // 调用
        planUserService.sendPlanStartRemindNotice(plan);
        // 断言：只通知在训学员
        String startTime = LocalDateTimeUtil.formatNormal(plan.getStartTime());
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(message -> STUDENT_ID.equals(message.getUserId())
                && LmsNotifyTemplateConstants.PLAN_START_REMIND.equals(message.getTemplateCode())
                && plan.getName().equals(message.getTemplateParams().get("planName"))
                && startTime.equals(message.getTemplateParams().get("startTime"))));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(message -> OTHER_STUDENT_ID.equals(message.getUserId())));
    }

    @Test
    public void testValidateCatalogPlan_success() {
        // mock 数据：学员在部门范围内
        LmsPlanDO plan = createDeptPlan(DEPT_ID);

        // 调用
        LmsPlanDO result = planUserService.validateCatalogPlan(plan.getId(), STUDENT_ID);
        // 断言
        assertEquals(plan.getId(), result.getId());
    }

    @Test
    public void testValidateCatalogPlan_outOfScope() {
        // mock 数据：学员不在部门范围内
        LmsPlanDO plan = createDeptPlan(OTHER_DEPT_ID);

        // 调用，并断言异常
        assertServiceException(() -> planUserService.validateCatalogPlan(plan.getId(), STUDENT_ID), PORTAL_PLAN_OUT_OF_SCOPE);
    }

    @Test
    public void testSearchCatalogPlanList() {
        // mock 数据
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LmsPlanDO namePlan = createDeptPlan(DEPT_ID);
        planMapper.updateById(new LmsPlanDO().setId(namePlan.getId()).setName("Safety 安全周")
                .setStartTime(now.minusDays(2))); // 名称命中，忽略大小写
        LmsPlanDO descriptionPlan = createSelfPlan(0, 0);
        planMapper.updateById(new LmsPlanDO().setId(descriptionPlan.getId()).setDescription("年度 SAFETY 演练")
                .setStartTime(now.minusDays(1))); // 说明命中，全员范围
        LmsPlanDO outScopePlan = createDeptPlan(OTHER_DEPT_ID);
        planMapper.updateById(new LmsPlanDO().setId(outScopePlan.getId()).setName("safety 外部")); // 不在人群范围内
        LmsPlanDO assignPlan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        planMapper.updateById(new LmsPlanDO().setId(assignPlan.getId()).setName("safety 指派")); // 不开放报名
        LmsPlanDO draftPlan = createSelfPlan(0, 0);
        planMapper.updateById(new LmsPlanDO().setId(draftPlan.getId()).setName("safety 草稿")
                .setStatus(LmsPlanStatusEnum.DRAFT.getStatus())); // 未发布
        createSelfPlan(0, 0); // 未命中

        // 调用
        List<LmsPlanDO> list = planUserService.searchCatalogPlanList("safety", STUDENT_ID, 10);
        // 断言：按开始时间正序
        assertEquals(Arrays.asList(namePlan.getId(), descriptionPlan.getId()), convertList(list, LmsPlanDO::getId));

        // 调用
        List<LmsPlanDO> limitList = planUserService.searchCatalogPlanList("safety", STUDENT_ID, 1);
        // 断言：按数量截取
        assertEquals(Collections.singletonList(namePlan.getId()), convertList(limitList, LmsPlanDO::getId));
    }

    private LmsPlanDO createSelfPlan(Integer maxCount, Integer enrolledCount) {
        return createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setMaxCount(maxCount).setEnrolledCount(enrolledCount)
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
    }

    private LmsPlanDO createDeptPlan(Long deptId) {
        return createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.DEPT.getType()).setScopeIds(Collections.singletonList(deptId))
                .setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        return createPlan(new LmsPlanDO().setStatus(status.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()));
    }

    private LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7));
        planMapper.insert(plan);
        return plan;
    }

    private LmsPlanCourseDO createPlanCourse(Long planId) {
        LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(planId).setCourseId(randomLongId())
                .setRequired(true).setSort(0);
        planCourseMapper.insert(planCourse);
        return planCourse;
    }

    private LmsPlanUserDO createPlanUser(Long planId, Long userId, LmsPlanUserSourceEnum source, LmsPlanUserStatusEnum status) {
        LmsPlanUserDO planUser = new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(source.getSource()).setStatus(status.getStatus()).setEnrollTime(LocalDateTime.now());
        planUserMapper.insert(planUser);
        return planUser;
    }

    private void updateLastRemindTime(Long planUserId, LocalDateTime lastRemindTime) {
        planUserMapper.updateById(new LmsPlanUserDO().setId(planUserId).setLastRemindTime(lastRemindTime));
    }

    private LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId, LmsEnrollmentStatusEnum status) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(DEPT_ID).setCourseId(courseId)
                .setPlanId(planId).setStatus(status.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private Integer getPlanUserStatus(Long planId, Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        return planUser == null ? null : planUser.getStatus();
    }

    private static AdminUserRespDTO buildUser(Long id) {
        return new AdminUserRespDTO().setId(id).setStatus(CommonStatusEnum.ENABLE.getStatus()).setDeptId(DEPT_ID);
    }

    private static LmsPlanUserAssignReqVO buildAssignReqVO(Long planId) {
        return new LmsPlanUserAssignReqVO().setPlanId(planId).setUserIds(Collections.singletonList(STUDENT_ID));
    }

}
