package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingReplayUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanAttendanceMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.enums.plan.LmsAttendanceStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsSignTypeEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerServiceImpl;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.bo.LmsSignTokenRespBO;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanAttendanceServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanAttendanceServiceImpl.class, LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class,
        LmsPlanScheduleServiceImpl.class, LmsLecturerServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsSignTokenRedisDAO.class})
public class LmsPlanAttendanceServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 讲师用户编号
     */
    private static final Long TEACHER_ID = 200L;
    /**
     * 另一讲师用户编号
     */
    private static final Long OTHER_TEACHER_ID = 201L;
    /**
     * 计划协作者/助教用户编号
     */
    private static final Long ASSISTANT_ID = 300L;
    /**
     * 学员所在的部门编号
     */
    private static final Long DEPT_ID = 10L;
    /**
     * 签到口令
     */
    private static final String SIGN_CODE = "123456";

    @Resource
    private LmsPlanAttendanceServiceImpl attendanceService;

    @Resource
    private LmsPlanAttendanceMapper attendanceMapper;
    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;
    @Resource
    private LmsPlanScheduleMapper scheduleMapper;
    @Resource
    private LmsLecturerMapper lecturerMapper;

    @Resource
    private LmsSignTokenRedisDAO signTokenRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsCourseService courseService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private LmsCertificateService certificateService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    private LmsPlanDO plan;
    private LmsLecturerDO lecturer;
    private LmsPlanScheduleDO schedule;

    @BeforeEach
    public void setUp() {
        // 清空 Redis，避免签到口令影响其他用例
        stringRedisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });

        // mock 数据：进行中的计划，10 分钟后开始的场次，学员在训
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan = new LmsPlanDO().setName("新员工培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
        lecturer = new LmsLecturerDO().setUserId(TEACHER_ID).setName("王老师").setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        schedule = createSchedule(now.plusMinutes(10));
        createPlanUser(STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
    }

    @Test
    public void testGetTeachingSchedulePage_owner() {
        // 准备参数
        LmsTeachingSchedulePageReqVO reqVO = new LmsTeachingSchedulePageReqVO();

        // 调用：归属讲师查询
        PageResult<LmsPlanScheduleDO> pageResult = attendanceService.getTeachingSchedulePage(reqVO, TEACHER_ID);
        // 断言：返回本人的场次
        assertEquals(1, pageResult.getTotal());
        assertEquals(schedule.getId(), pageResult.getList().get(0).getId());

        // 调用：其他讲师查询
        pageResult = attendanceService.getTeachingSchedulePage(reqVO, OTHER_TEACHER_ID);
        // 断言：不返回他人的场次
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    @Test
    public void testGetTeachingSchedulePage_queryAll() {
        // 准备参数
        LmsTeachingSchedulePageReqVO reqVO = new LmsTeachingSchedulePageReqVO().setQueryAll(true);
        // mock 方法：拥有查看全部的权限
        when(permissionApi.hasAnyPermissions(eq(OTHER_TEACHER_ID), eq(LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL)))
                .thenReturn(true);

        // 调用
        PageResult<LmsPlanScheduleDO> pageResult = attendanceService.getTeachingSchedulePage(reqVO, OTHER_TEACHER_ID);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(schedule.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetTeachingSchedulePage_queryAllDenied() {
        // 准备参数
        LmsTeachingSchedulePageReqVO reqVO = new LmsTeachingSchedulePageReqVO().setQueryAll(true);

        // 调用，并断言异常：没有权限时，不能通过参数查看全部
        assertServiceException(() -> attendanceService.getTeachingSchedulePage(reqVO, OTHER_TEACHER_ID), TEACHING_QUERY_ALL_DENIED);
    }

    @Test
    public void testGetTeachingSchedulePage_assistant() {
        // mock 数据：当前计划的协作者/助教
        updatePlanAssistantUserIds(Collections.singletonList(ASSISTANT_ID));
        // mock 数据：讲师作为协作者/助教的另一计划，由外聘讲师授课
        LmsPlanDO otherPlan = new LmsPlanDO().setName("管理培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setStartTime(plan.getStartTime()).setEndTime(plan.getEndTime())
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode())
                .setAssistantUserIds(Collections.singletonList(TEACHER_ID));
        planMapper.insert(otherPlan);
        LmsLecturerDO otherLecturer = new LmsLecturerDO().setName("外聘讲师").setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(otherLecturer);
        LmsPlanScheduleDO otherSchedule = createSchedule(otherPlan.getId(), otherLecturer, LocalDateTime.now().plusDays(1));
        // 准备参数
        LmsTeachingSchedulePageReqVO reqVO = new LmsTeachingSchedulePageReqVO();

        // 调用：协作者/助教查询
        PageResult<LmsPlanScheduleDO> pageResult = attendanceService.getTeachingSchedulePage(reqVO, ASSISTANT_ID);
        // 断言：只返回协作计划的场次
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(schedule.getId()), convertList(pageResult.getList(), LmsPlanScheduleDO::getId));

        // 调用：讲师查询
        pageResult = attendanceService.getTeachingSchedulePage(reqVO, TEACHER_ID);
        // 断言：返回本人授课的场次，以及协作计划的场次，按开始时间倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(otherSchedule.getId(), schedule.getId()), convertList(pageResult.getList(), LmsPlanScheduleDO::getId));
    }

    @Test
    public void testCreateSignToken_success() {
        // 调用
        LmsSignTokenRespBO token = attendanceService.createSignToken(schedule.getId(), TEACHER_ID);
        // 断言：写入签到口令
        assertEquals(token.getCode(), signTokenRedisDAO.get(schedule.getId()));
        assertTrue(token.getExpireTime().isAfter(LocalDateTime.now()));
    }

    @Test
    public void testCreateSignToken_notOwner() {
        // 调用，并断言异常
        assertServiceException(() -> attendanceService.createSignToken(schedule.getId(), OTHER_TEACHER_ID), TEACHING_NOT_OWNER);
        // 断言：没有写入签到口令
        assertNull(signTokenRedisDAO.get(schedule.getId()));
    }

    @Test
    public void testCreateSignToken_lecturerUserChanged() {
        // mock 数据：讲师改绑用户
        lecturerMapper.updateById(new LmsLecturerDO().setId(lecturer.getId()).setUserId(OTHER_TEACHER_ID));

        // 调用，并断言异常：原用户立即失去权限
        assertServiceException(() -> attendanceService.createSignToken(schedule.getId(), TEACHER_ID), TEACHING_NOT_OWNER);
        // 断言：没有写入签到口令
        assertNull(signTokenRedisDAO.get(schedule.getId()));

        // 调用：新用户生成签到口令
        LmsSignTokenRespBO token = attendanceService.createSignToken(schedule.getId(), OTHER_TEACHER_ID);
        // 断言：写入签到口令
        assertEquals(token.getCode(), signTokenRedisDAO.get(schedule.getId()));
    }

    @Test
    public void testCreateSignToken_notOpen() {
        // mock 数据：1 天后开始的场次
        Long futureId = createSchedule(LocalDateTime.now().plusDays(1)).getId();

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.createSignToken(futureId, TEACHER_ID), ATTENDANCE_SIGN_NOT_OPEN);
        // 断言：没有写入签到口令
        assertNull(signTokenRedisDAO.get(futureId));
    }

    @Test
    public void testCreateSignToken_cancelled() {
        // mock 数据：场次已取消
        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(schedule.getId())
                .setStatus(LmsPlanScheduleStatusEnum.CANCELLED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.createSignToken(schedule.getId(), TEACHER_ID), SCHEDULE_CANCELLED);
        // 断言：没有写入签到口令
        assertNull(signTokenRedisDAO.get(schedule.getId()));
    }

    @Test
    public void testSignIn_success() {
        // mock 数据
        signTokenRedisDAO.set(schedule.getId(), SIGN_CODE);
        // 准备参数
        LmsPortalSignInReqVO reqVO = buildSignInReqVO(SIGN_CODE);

        // 调用
        attendanceService.signIn(reqVO, STUDENT_ID);
        // 断言：签到，并因满足唯一的必到场次而结业
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsAttendanceStatusEnum.NORMAL.getStatus(), attendance.getStatus());
        assertEquals(LmsSignTypeEnum.SELF.getType(), attendance.getSignType());
        assertNotNull(attendance.getSignInTime());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(STUDENT_ID));
    }

    @Test
    public void testSignIn_notInPlan() {
        // mock 数据
        signTokenRedisDAO.set(schedule.getId(), SIGN_CODE);
        // 准备参数
        LmsPortalSignInReqVO reqVO = buildSignInReqVO(SIGN_CODE);

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.signIn(reqVO, OTHER_STUDENT_ID), ATTENDANCE_USER_NOT_IN_PLAN);
        // 断言：没有写入考勤
        assertEquals(0, attendanceMapper.selectCount());
    }

    @Test
    public void testSignIn_codeInvalid() {
        // mock 数据
        signTokenRedisDAO.set(schedule.getId(), SIGN_CODE);
        // 准备参数
        LmsPortalSignInReqVO reqVO = buildSignInReqVO("654321");

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.signIn(reqVO, STUDENT_ID), ATTENDANCE_SIGN_CODE_INVALID);
        // 断言：没有写入考勤
        assertEquals(0, attendanceMapper.selectCount());
    }

    @Test
    public void testSignIn_alreadySigned() {
        // mock 数据：迟到签到过
        signTokenRedisDAO.set(schedule.getId(), SIGN_CODE);
        createAttendance(schedule.getId(), STUDENT_ID, LmsAttendanceStatusEnum.LATE, LocalDateTime.now());
        // 准备参数
        LmsPortalSignInReqVO reqVO = buildSignInReqVO(SIGN_CODE);

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.signIn(reqVO, STUDENT_ID), ATTENDANCE_ALREADY_SIGNED);
        // 断言：考勤状态未变
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsAttendanceStatusEnum.LATE.getStatus(), attendance.getStatus());
    }

    @Test
    public void testGetAttendancePage_status() {
        // mock 数据：一人已签到；一人未签到，但签到过其他场次；已退班的不展示
        createPlanUser(OTHER_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(OTHER_TEACHER_ID, LmsPlanUserStatusEnum.QUIT);
        LmsPlanScheduleDO otherSchedule = createSchedule(LocalDateTime.now().plusDays(1));
        createAttendance(schedule.getId(), STUDENT_ID, LmsAttendanceStatusEnum.NORMAL, LocalDateTime.now());
        createAttendance(otherSchedule.getId(), OTHER_STUDENT_ID, LmsAttendanceStatusEnum.NORMAL, LocalDateTime.now());

        // 调用，并断言：没有考勤状态时，返回全部在班学员
        assertEquals(Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID), getAttendanceUserIds(null));

        // 调用，并断言：只返回未签到的学员
        assertEquals(Collections.singletonList(OTHER_STUDENT_ID), getAttendanceUserIds(LmsPlanAttendanceDO.STATUS_NONE));

        // 调用，并断言：按考勤状态过滤
        assertEquals(Collections.singletonList(STUDENT_ID), getAttendanceUserIds(LmsAttendanceStatusEnum.NORMAL.getStatus()));
        assertTrue(getAttendanceUserIds(LmsAttendanceStatusEnum.ABSENT.getStatus()).isEmpty());
    }

    @Test
    public void testUpdateAttendance_absent() {
        // 准备参数
        LmsTeachingAttendanceUpdateReqVO reqVO = buildAttendanceUpdateReqVO(
                Collections.singletonList(STUDENT_ID), LmsAttendanceStatusEnum.ABSENT);

        // 调用
        attendanceService.updateAttendance(reqVO, TEACHER_ID);
        // 断言：缺勤不写签到时间，学员仍在训
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsAttendanceStatusEnum.ABSENT.getStatus(), attendance.getStatus());
        assertEquals(LmsSignTypeEnum.MANUAL.getType(), attendance.getSignType());
        assertNull(attendance.getSignInTime());
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(STUDENT_ID));
    }

    @Test
    public void testUpdateAttendance_batch() {
        // mock 数据：两名学员在训，其中一人已缺勤
        createPlanUser(OTHER_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        createAttendance(schedule.getId(), STUDENT_ID, LmsAttendanceStatusEnum.ABSENT, null);
        // 准备参数：批量改为正常，包含重复的编号
        LmsTeachingAttendanceUpdateReqVO reqVO = buildAttendanceUpdateReqVO(
                Arrays.asList(OTHER_STUDENT_ID, STUDENT_ID, OTHER_STUDENT_ID), LmsAttendanceStatusEnum.NORMAL);

        // 调用
        attendanceService.updateAttendance(reqVO, TEACHER_ID);
        // 断言：每人一条考勤，并重算结业
        assertEquals(2, attendanceMapper.selectCount());
        for (Long studentId : Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID)) {
            LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), studentId);
            assertEquals(LmsAttendanceStatusEnum.NORMAL.getStatus(), attendance.getStatus());
            assertEquals(LmsSignTypeEnum.MANUAL.getType(), attendance.getSignType());
            assertNotNull(attendance.getSignInTime());
            assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(studentId));
        }
    }

    @Test
    public void testUpdateAttendance_notOwner() {
        // 准备参数
        LmsTeachingAttendanceUpdateReqVO reqVO = buildAttendanceUpdateReqVO(
                Collections.singletonList(STUDENT_ID), LmsAttendanceStatusEnum.ABSENT);

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.updateAttendance(reqVO, OTHER_TEACHER_ID), TEACHING_NOT_OWNER);
        // 断言：没有写入考勤
        assertEquals(0, attendanceMapper.selectCount());
    }

    @Test
    public void testUpdateAttendance_assistant() {
        // mock 数据：当前计划的协作者/助教
        updatePlanAssistantUserIds(Collections.singletonList(ASSISTANT_ID));
        // 准备参数
        LmsTeachingAttendanceUpdateReqVO reqVO = buildAttendanceUpdateReqVO(
                Collections.singletonList(STUDENT_ID), LmsAttendanceStatusEnum.ABSENT);

        // 调用
        attendanceService.updateAttendance(reqVO, ASSISTANT_ID);
        // 断言：协作者/助教可以登记考勤
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsAttendanceStatusEnum.ABSENT.getStatus(), attendance.getStatus());

        // mock 数据：移除协作者/助教
        updatePlanAssistantUserIds(Collections.emptyList());

        // 调用，并断言异常：移除后立即失去权限
        assertServiceException(() -> attendanceService.createSignToken(schedule.getId(), ASSISTANT_ID), TEACHING_NOT_OWNER);
        // 断言：没有写入签到口令
        assertNull(signTokenRedisDAO.get(schedule.getId()));
    }

    @Test
    public void testUpdateAttendance_notInPlan() {
        // 准备参数：包含不在计划内的用户
        LmsTeachingAttendanceUpdateReqVO reqVO = buildAttendanceUpdateReqVO(
                Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID), LmsAttendanceStatusEnum.NORMAL);

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.updateAttendance(reqVO, TEACHER_ID), ATTENDANCE_USER_NOT_IN_PLAN);
        // 断言：整体回滚，在班学员的考勤也不保存
        assertEquals(0, attendanceMapper.selectCount());
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(STUDENT_ID));
    }

    @Test
    public void testUpdateReplay_success() {
        // 准备参数
        LmsTeachingReplayUpdateReqVO reqVO = new LmsTeachingReplayUpdateReqVO().setScheduleId(schedule.getId())
                .setReplayUrl("http://files.test/20261226/replay.mp4");

        // 调用
        attendanceService.updateReplay(reqVO, TEACHER_ID);
        // 断言：只更新回放地址
        LmsPlanScheduleDO dbSchedule = scheduleMapper.selectById(schedule.getId());
        assertEquals(reqVO.getReplayUrl(), dbSchedule.getReplayUrl());
        assertEquals(schedule.getTitle(), dbSchedule.getTitle());
    }

    @Test
    public void testUpdateReplay_notOwner() {
        // mock 数据：已有回放地址
        String replayUrl = "http://files.test/20261226/old.mp4";
        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(schedule.getId()).setReplayUrl(replayUrl));
        // 准备参数
        LmsTeachingReplayUpdateReqVO reqVO = new LmsTeachingReplayUpdateReqVO().setScheduleId(schedule.getId())
                .setReplayUrl("http://files.test/20261226/replay.mp4");

        // 调用，并断言异常
        assertServiceException(() -> attendanceService.updateReplay(reqVO, OTHER_TEACHER_ID), TEACHING_NOT_OWNER);
        // 断言：回放地址未变
        assertEquals(replayUrl, scheduleMapper.selectById(schedule.getId()).getReplayUrl());
    }

    private void updatePlanAssistantUserIds(List<Long> assistantUserIds) {
        planMapper.updateById(new LmsPlanDO().setId(plan.getId()).setAssistantUserIds(assistantUserIds));
    }

    private LmsPlanScheduleDO createSchedule(LocalDateTime startTime) {
        return createSchedule(plan.getId(), lecturer, startTime);
    }

    private LmsPlanScheduleDO createSchedule(Long planId, LmsLecturerDO scheduleLecturer, LocalDateTime startTime) {
        LmsPlanScheduleDO schedule = new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(scheduleLecturer.getId()).setLecturerName(scheduleLecturer.getName())
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private void createPlanUser(Long userId, LmsPlanUserStatusEnum status) {
        planUserMapper.insert(new LmsPlanUserDO().setPlanId(plan.getId()).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now()));
    }

    private void createAttendance(Long scheduleId, Long userId, LmsAttendanceStatusEnum status, LocalDateTime signInTime) {
        attendanceMapper.insert(new LmsPlanAttendanceDO().setPlanId(plan.getId()).setScheduleId(scheduleId)
                .setUserId(userId).setDeptId(DEPT_ID).setStatus(status.getStatus())
                .setSignType(LmsSignTypeEnum.SELF.getType()).setSignInTime(signInTime));
    }

    private Integer getPlanUserStatus(Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(plan.getId(), userId);
        return planUser == null ? null : planUser.getStatus();
    }

    private List<Long> getAttendanceUserIds(Integer status) {
        LmsTeachingAttendancePageReqVO reqVO = new LmsTeachingAttendancePageReqVO()
                .setScheduleId(schedule.getId()).setStatus(status);
        PageResult<LmsPlanUserDO> pageResult = attendanceService.getAttendancePage(reqVO, TEACHER_ID);
        return convertList(pageResult.getList(), LmsPlanUserDO::getUserId);
    }

    private LmsTeachingAttendanceUpdateReqVO buildAttendanceUpdateReqVO(List<Long> userIds, LmsAttendanceStatusEnum status) {
        return new LmsTeachingAttendanceUpdateReqVO().setScheduleId(schedule.getId()).setUserIds(userIds)
                .setStatus(status.getStatus());
    }

    private LmsPortalSignInReqVO buildSignInReqVO(String code) {
        return new LmsPortalSignInReqVO().setScheduleId(schedule.getId()).setCode(code);
    }

}
