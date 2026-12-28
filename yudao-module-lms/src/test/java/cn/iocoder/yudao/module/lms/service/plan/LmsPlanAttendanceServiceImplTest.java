package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceImportExcelVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceImportRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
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
import cn.iocoder.yudao.module.lms.service.cert.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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
@Import({LmsPlanAttendanceServiceImpl.class, LmsPlanUserServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsSignTokenRedisDAO.class})
public class LmsPlanAttendanceServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long TEACHER_ID = 200L;
    private static final Long OTHER_TEACHER_ID = 201L;
    private static final Long DEPT_ID = 10L;

    @Resource
    private LmsPlanAttendanceService attendanceService;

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
    private StringRedisTemplate stringRedisTemplate;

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
        // 清空 Redis，避免签到口令、签到失败次数影响其他用例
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
        schedule = createSchedule(plan.getId(), lecturer, LocalDateTime.now().plusMinutes(10));
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
    }

    @Test
    public void testGetTeachingSchedulePage_ownerAndQueryAll() {
        LmsTeachingSchedulePageReqVO reqVO = new LmsTeachingSchedulePageReqVO();

        // 只能看到本人的场次
        assertEquals(1, attendanceService.getTeachingSchedulePage(TEACHER_ID, reqVO).getTotal());
        assertEquals(0, attendanceService.getTeachingSchedulePage(OTHER_TEACHER_ID, reqVO).getTotal());
        // 没有权限时，不能通过参数查看全部
        reqVO.setQueryAll(true);
        assertServiceException(() -> attendanceService.getTeachingSchedulePage(OTHER_TEACHER_ID, reqVO), TEACHING_QUERY_ALL_DENIED);
        when(permissionApi.hasAnyPermissions(OTHER_TEACHER_ID, LmsPermissionConstants.TEACHING_SCHEDULE_QUERY_ALL)).thenReturn(true);
        assertEquals(1, attendanceService.getTeachingSchedulePage(OTHER_TEACHER_ID, reqVO).getTotal());
    }

    @Test
    public void testCreateSignToken_notOwner() {
        assertServiceException(() -> attendanceService.createSignToken(OTHER_TEACHER_ID, schedule.getId()), TEACHING_NOT_OWNER);

        // 讲师改绑用户后，原用户立即失去权限
        lecturerMapper.updateById(new LmsLecturerDO().setId(lecturer.getId()).setUserId(OTHER_TEACHER_ID));
        assertServiceException(() -> attendanceService.createSignToken(TEACHER_ID, schedule.getId()), TEACHING_NOT_OWNER);
        assertNotNull(attendanceService.createSignToken(OTHER_TEACHER_ID, schedule.getId()));
    }

    @Test
    public void testSignIn_success() {
        String code = attendanceService.createSignToken(TEACHER_ID, schedule.getId());

        // 调用
        attendanceService.signIn(STUDENT_ID, buildSignInReqVO(code));
        // 断言：签到，并因满足唯一的必到场次而结业
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsAttendanceStatusEnum.NORMAL.getStatus(), attendance.getStatus());
        assertEquals(LmsSignTypeEnum.SELF.getType(), attendance.getSignType());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
    }

    @Test
    public void testSignIn_notInPlan() {
        String code = attendanceService.createSignToken(TEACHER_ID, schedule.getId());

        assertServiceException(() -> attendanceService.signIn(OTHER_STUDENT_ID, buildSignInReqVO(code)),
                ATTENDANCE_USER_NOT_IN_PLAN);
    }

    @Test
    public void testSignIn_lockedAfterErrors() {
        String code = attendanceService.createSignToken(TEACHER_ID, schedule.getId());

        // 连续输错 10 次后锁定，正确的口令也不能通过
        for (int i = 0; i < 10; i++) {
            assertServiceException(() -> attendanceService.signIn(STUDENT_ID, buildSignInReqVO("wrong")),
                    ATTENDANCE_SIGN_CODE_INVALID);
        }
        assertServiceException(() -> attendanceService.signIn(STUDENT_ID, buildSignInReqVO(code)),
                ATTENDANCE_SIGN_LOCKED);
        assertNull(attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID));
    }

    @Test
    public void testSignIn_notOpenOrCancelled() {
        LmsPlanScheduleDO future = createSchedule(plan.getId(), lecturer, LocalDateTime.now().plusDays(1));
        assertServiceException(() -> attendanceService.createSignToken(TEACHER_ID, future.getId()), ATTENDANCE_SIGN_NOT_OPEN);

        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(schedule.getId())
                .setStatus(LmsPlanScheduleStatusEnum.CANCELLED.getStatus()));
        assertServiceException(() -> attendanceService.createSignToken(TEACHER_ID, schedule.getId()), SCHEDULE_CANCELLED);
    }

    @Test
    public void testGetAttendancePage_status() {
        // mock 数据：一人已签到；一人未签到，但签到过其他场次；已退班的不展示
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), OTHER_TEACHER_ID, LmsPlanUserStatusEnum.QUIT);
        LmsPlanScheduleDO otherSchedule = createSchedule(plan.getId(), lecturer, LocalDateTime.now().plusDays(1));
        createAttendance(schedule.getId(), STUDENT_ID);
        createAttendance(otherSchedule.getId(), OTHER_STUDENT_ID);

        // 调用，并断言：没有考勤状态时，返回全部在班学员
        assertEquals(Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID), getAttendanceUserIds(null));
        // 调用，并断言：0 表示未签到
        assertEquals(Collections.singletonList(OTHER_STUDENT_ID), getAttendanceUserIds(0));
        // 调用，并断言：按考勤状态过滤
        assertEquals(Collections.singletonList(STUDENT_ID), getAttendanceUserIds(LmsAttendanceStatusEnum.NORMAL.getStatus()));
        assertTrue(getAttendanceUserIds(LmsAttendanceStatusEnum.ABSENT.getStatus()).isEmpty());
    }

    private void createAttendance(Long scheduleId, Long userId) {
        attendanceMapper.insert(new LmsPlanAttendanceDO().setPlanId(plan.getId()).setScheduleId(scheduleId)
                .setUserId(userId).setDeptId(DEPT_ID).setStatus(LmsAttendanceStatusEnum.NORMAL.getStatus())
                .setSignType(LmsSignTypeEnum.SELF.getType()));
    }

    private List<Long> getAttendanceUserIds(Integer status) {
        LmsTeachingAttendancePageReqVO reqVO = new LmsTeachingAttendancePageReqVO();
        reqVO.setScheduleId(schedule.getId());
        reqVO.setStatus(status);
        return convertList(attendanceService.getAttendancePage(TEACHER_ID, reqVO).getList(), LmsPlanUserDO::getUserId);
    }

    @Test
    public void testUpdateAttendance() {
        LmsTeachingAttendanceUpdateReqVO reqVO = new LmsTeachingAttendanceUpdateReqVO();
        reqVO.setScheduleId(schedule.getId());
        reqVO.setUserId(STUDENT_ID);
        reqVO.setStatus(LmsAttendanceStatusEnum.ABSENT.getStatus());

        // 非归属讲师不能修改
        assertServiceException(() -> attendanceService.updateAttendance(OTHER_TEACHER_ID, reqVO), TEACHING_NOT_OWNER);
        // 缺勤不写签到时间，学员仍在训
        attendanceService.updateAttendance(TEACHER_ID, reqVO);
        LmsPlanAttendanceDO attendance = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), STUDENT_ID);
        assertEquals(LmsSignTypeEnum.MANUAL.getType(), attendance.getSignType());
        assertNull(attendance.getSignInTime());
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        // 不在计划内的用户不能补签
        reqVO.setUserId(OTHER_STUDENT_ID);
        assertServiceException(() -> attendanceService.updateAttendance(TEACHER_ID, reqVO), ATTENDANCE_USER_NOT_IN_PLAN);
    }

    @Test
    public void testImportAttendanceList() {
        LmsTeachingAttendanceImportExcelVO item = new LmsTeachingAttendanceImportExcelVO();
        item.setUsername("user" + STUDENT_ID);
        item.setDurationMinutes(30);
        // mock 方法
        AdminUserRespDTO student = new AdminUserRespDTO();
        student.setId(STUDENT_ID);
        student.setUsername("user" + STUDENT_ID);
        when(adminUserApi.getUserList(eq(Collections.singleton(STUDENT_ID)))).thenReturn(Collections.singletonList(student));

        // 已有自助签到记录时，导入更新原记录
        LmsPlanAttendanceDO attendance = new LmsPlanAttendanceDO().setPlanId(plan.getId()).setScheduleId(schedule.getId())
                .setUserId(STUDENT_ID).setDeptId(DEPT_ID).setStatus(LmsAttendanceStatusEnum.NORMAL.getStatus())
                .setSignType(LmsSignTypeEnum.SELF.getType());
        attendanceMapper.insert(attendance);
        LmsTeachingAttendanceImportRespVO respVO = attendanceService.importAttendanceList(TEACHER_ID, schedule.getId(), Collections.singletonList(item));
        assertEquals(1, respVO.getSuccessCount());
        LmsPlanAttendanceDO dbAttendance = attendanceMapper.selectById(attendance.getId());
        assertEquals(LmsSignTypeEnum.IMPORT.getType(), dbAttendance.getSignType());
        assertEquals(1800, dbAttendance.getDuration());

        // 人工修正后，导入不覆盖
        attendanceMapper.updateById(new LmsPlanAttendanceDO().setId(attendance.getId())
                .setStatus(LmsAttendanceStatusEnum.ABSENT.getStatus()).setSignType(LmsSignTypeEnum.MANUAL.getType()));
        respVO = attendanceService.importAttendanceList(TEACHER_ID, schedule.getId(), Collections.singletonList(item));
        assertEquals(0, respVO.getSuccessCount());
        assertEquals(1, respVO.getFailureMessages().size());
        // 查询之后才被人工修正的，更新时也不覆盖
        assertEquals(0, attendanceMapper.updateByIdAndSignTypeNot(attendance.getId(), LmsSignTypeEnum.MANUAL.getType(),
                new LmsPlanAttendanceDO().setStatus(LmsAttendanceStatusEnum.NORMAL.getStatus())));
        assertEquals(LmsAttendanceStatusEnum.ABSENT.getStatus(), attendanceMapper.selectById(attendance.getId()).getStatus());
    }

    private LmsPlanScheduleDO createSchedule(Long planId, LmsLecturerDO lecturer, LocalDateTime startTime) {
        LmsPlanScheduleDO schedule = new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(lecturer.getId()).setLecturerName(lecturer.getName())
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private void createPlanUser(Long planId, Long userId, LmsPlanUserStatusEnum status) {
        planUserMapper.insert(new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now()));
    }

    private Integer getPlanUserStatus(Long planId, Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        return planUser == null ? null : planUser.getStatus();
    }

    private LmsPortalSignInReqVO buildSignInReqVO(String code) {
        LmsPortalSignInReqVO reqVO = new LmsPortalSignInReqVO();
        reqVO.setScheduleId(schedule.getId());
        reqVO.setCode(code);
        return reqVO;
    }

}
