package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanScheduleServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanScheduleServiceImpl.class, LmsLecturerServiceImpl.class, LmsSignTokenRedisDAO.class})
public class LmsPlanScheduleServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 讲师用户编号
     */
    private static final Long TEACHER_ID = 200L;
    /**
     * 签到口令
     */
    private static final String SIGN_CODE = "123456";

    @Resource
    private LmsPlanScheduleServiceImpl scheduleService;

    @Resource
    private LmsPlanScheduleMapper scheduleMapper;
    @Resource
    private LmsLecturerMapper lecturerMapper;

    @Resource
    private LmsSignTokenRedisDAO signTokenRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsPlanAttendanceService attendanceService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        // 清空 Redis，避免签到口令影响其他用例
        stringRedisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    @Test
    public void testCreateSchedule_success() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer();
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.DRAFT);
        // 准备参数
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(planId).setLecturerId(lecturer.getId());

        // 调用
        Long id = scheduleService.createSchedule(reqVO);
        // 断言：冗余讲师姓名，未选择直播平台时为空串
        LmsPlanScheduleDO schedule = scheduleMapper.selectById(id);
        assertEquals(planId, schedule.getPlanId());
        assertEquals(lecturer.getName(), schedule.getLecturerName());
        assertEquals("", schedule.getLivePlatform());
        assertEquals(LmsPlanScheduleStatusEnum.NORMAL.getStatus(), schedule.getStatus());
    }

    @Test
    public void testCreateSchedule_planFinished() {
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.FINISHED);
        // 准备参数
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(planId);

        // 调用，并断言异常
        assertServiceException(() -> scheduleService.createSchedule(reqVO), PLAN_STATUS_CANNOT_UPDATE);
        // 断言：没有新增排课
        assertEquals(0, scheduleMapper.selectCount());
    }

    @Test
    public void testCreateSchedule_courseNotInPlan() {
        // mock 方法：计划内是另一门课程
        Long planId = mockPlan(LmsPlanStatusEnum.DRAFT);
        LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(planId).setCourseId(1L);
        when(planService.getPlanCourseListByPlanIds(eq(Collections.singleton(planId)))).thenReturn(Collections.singletonList(planCourse));
        // 准备参数
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(planId).setCourseId(2L);

        // 调用，并断言异常
        assertServiceException(() -> scheduleService.createSchedule(reqVO), SCHEDULE_COURSE_NOT_IN_PLAN);
        // 断言：没有新增排课
        assertEquals(0, scheduleMapper.selectCount());
    }

    @Test
    public void testUpdateSchedule_success() {
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.DRAFT);
        // mock 数据：已选择直播平台
        Long id = createSchedule(planId).getId();
        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(id).setLivePlatform("1"));
        // 准备参数：清空直播平台
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(planId).setId(id).setLivePlatform(null);

        // 调用
        scheduleService.updateSchedule(reqVO);
        // 断言
        LmsPlanScheduleDO schedule = scheduleMapper.selectById(id);
        assertEquals(reqVO.getTitle(), schedule.getTitle());
        assertEquals("", schedule.getLivePlatform());
        // 断言：必到没有变化时，不重算结业
        verify(planUserService, never()).recalculatePlan(eq(planId));
    }

    @Test
    public void testUpdateSchedule_requiredChanged() {
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.PUBLISHED);
        // mock 数据
        Long id = createSchedule(planId).getId();
        // 准备参数：改为非必到
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(planId).setId(id).setRequired(false);

        // 调用
        scheduleService.updateSchedule(reqVO);
        // 断言：重算结业
        assertFalse(scheduleMapper.selectById(id).getRequired());
        verify(planUserService).recalculatePlan(eq(planId));
    }

    @Test
    public void testCancelSchedule_success() {
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.PUBLISHED);
        // mock 数据：已生成签到口令
        Long id = createSchedule(planId).getId();
        signTokenRedisDAO.set(id, SIGN_CODE);

        // 调用
        scheduleService.cancelSchedule(id);
        // 断言：排课已取消，签到口令失效，并重算结业
        assertEquals(LmsPlanScheduleStatusEnum.CANCELLED.getStatus(), scheduleMapper.selectById(id).getStatus());
        assertNull(signTokenRedisDAO.get(id));
        verify(planUserService).recalculatePlan(eq(planId));
    }

    @Test
    public void testCancelSchedule_cancelled() {
        // mock 数据：排课已取消
        Long planId = randomLongId();
        Long id = createSchedule(planId).getId();
        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(id).setStatus(LmsPlanScheduleStatusEnum.CANCELLED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> scheduleService.cancelSchedule(id), SCHEDULE_CANCELLED);
        // 断言：不重算结业
        verify(planUserService, never()).recalculatePlan(eq(planId));
    }

    @Test
    public void testDeleteSchedule_success() {
        // mock 方法
        Long planId = mockPlan(LmsPlanStatusEnum.PUBLISHED);
        // mock 数据：已生成签到口令
        Long id = createSchedule(planId).getId();
        Long otherId = createSchedule(planId).getId();
        signTokenRedisDAO.set(id, SIGN_CODE);

        // 调用
        scheduleService.deleteSchedule(id);
        // 断言：只删除指定的排课，签到口令失效，并重算结业
        assertNull(scheduleMapper.selectById(id));
        assertNotNull(scheduleMapper.selectById(otherId));
        assertNull(signTokenRedisDAO.get(id));
        verify(planUserService).recalculatePlan(eq(planId));
    }

    @Test
    public void testDeleteSchedule_hasAttendance() {
        // mock 数据：已生成签到口令
        LmsPlanDO plan = new LmsPlanDO().setId(randomLongId()).setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus());
        Long id = createSchedule(plan.getId()).getId();
        signTokenRedisDAO.set(id, SIGN_CODE);
        // mock 方法：已有签到记录
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);
        when(attendanceService.getAttendanceCountByScheduleId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> scheduleService.deleteSchedule(id), SCHEDULE_HAS_ATTENDANCE);
        // 断言：排课与签到口令未变
        assertNotNull(scheduleMapper.selectById(id));
        assertEquals(SIGN_CODE, signTokenRedisDAO.get(id));
    }

    private Long mockPlan(LmsPlanStatusEnum status) {
        LmsPlanDO plan = new LmsPlanDO().setId(randomLongId()).setStatus(status.getStatus());
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);
        return plan.getId();
    }

    private LmsLecturerDO createLecturer() {
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(TEACHER_ID).setName("王老师")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        return lecturer;
    }

    private LmsPlanScheduleDO createSchedule(Long planId) {
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);
        LmsPlanScheduleDO schedule = new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(0L).setLecturerName("").setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        scheduleMapper.insert(schedule);
        return schedule;
    }

    private static LmsPlanScheduleSaveReqVO buildSaveReqVO(Long planId) {
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);
        return new LmsPlanScheduleSaveReqVO().setPlanId(planId).setTitle("安全实操")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2));
    }

}
