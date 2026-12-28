package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanScheduleServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanScheduleServiceImpl.class, LmsLecturerServiceImpl.class})
public class LmsPlanScheduleServiceImplTest extends BaseDbUnitTest {

    private static final Long TEACHER_ID = 200L;

    @Resource
    private LmsPlanScheduleService scheduleService;

    @Resource
    private LmsPlanScheduleMapper scheduleMapper;
    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsLecturerMapper lecturerMapper;
    @Resource
    private LmsCourseMapper courseMapper;

    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsPlanAttendanceService attendanceService;
    @MockitoBean
    private LmsSignTokenRedisDAO signTokenRedisDAO;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateSchedule_success() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);

        Long id = scheduleService.createSchedule(buildSaveReqVO(plan, lecturer, LocalDateTime.now().plusDays(1)));

        // 冗余讲师姓名，未选择直播平台时为空串；不改变计划的培训形式
        LmsPlanScheduleDO schedule = scheduleMapper.selectById(id);
        assertEquals(lecturer.getName(), schedule.getLecturerName());
        assertEquals("", schedule.getLivePlatform());
        assertEquals(LmsPlanTrainModeEnum.ONLINE.getMode(), planMapper.selectById(plan.getId()).getTrainMode());
    }

    @Test
    public void testUpdateSchedule_livePlatform() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(plan, lecturer, LocalDateTime.now().plusDays(1));
        reqVO.setLivePlatform("1");
        Long id = scheduleService.createSchedule(reqVO);
        assertEquals("1", scheduleMapper.selectById(id).getLivePlatform());

        // 调用：清空直播平台
        reqVO.setId(id);
        reqVO.setLivePlatform(null);
        scheduleService.updateSchedule(reqVO);
        // 断言
        assertEquals("", scheduleMapper.selectById(id).getLivePlatform());
    }

    @Test
    public void testCreateSchedule_invalid() {
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);

        // 已结束的计划不能排课
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        assertServiceException(() -> scheduleService.createSchedule(buildSaveReqVO(finished, lecturer, startTime)),
                PLAN_STATUS_CANNOT_UPDATE);
        // 结束时间早于开始时间
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT), lecturer, startTime);
        reqVO.setEndTime(startTime.minusHours(1));
        assertServiceException(() -> scheduleService.createSchedule(reqVO), SCHEDULE_TIME_INVALID);
        // 课程不在计划内
        LmsPlanScheduleSaveReqVO courseReqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT), lecturer, startTime);
        courseReqVO.setCourseId(createCourse().getId());
        assertServiceException(() -> scheduleService.createSchedule(courseReqVO), SCHEDULE_COURSE_NOT_IN_PLAN);
    }

    @Test
    public void testDeleteSchedule_hasAttendance() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        createSchedule(plan.getId(), createLecturer(TEACHER_ID), LocalDateTime.now());
        Long id = scheduleMapper.selectList().get(0).getId();
        // mock 方法
        when(attendanceService.getAttendanceCountByScheduleId(eq(id))).thenReturn(1L, 0L);

        // 调用，并断言：已有签到记录，不允许删除
        assertServiceException(() -> scheduleService.deleteSchedule(id), SCHEDULE_HAS_ATTENDANCE);
        // 调用，并断言：没有签到记录，允许删除
        scheduleService.deleteSchedule(id);
        assertNull(scheduleMapper.selectById(id));
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LmsPlanDO plan = new LmsPlanDO().setName("新员工培训").setOwnerUserId(1L).setDeptId(10L)
                .setStatus(status.getStatus()).setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
        when(planService.validatePlanExists(eq(plan.getId()))).thenReturn(plan);
        return plan;
    }

    private LmsLecturerDO createLecturer(Long userId) {
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(userId).setName("讲师" + userId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        return lecturer;
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private void createSchedule(Long planId, LmsLecturerDO lecturer, LocalDateTime startTime) {
        scheduleMapper.insert(new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(lecturer.getId()).setLecturerName(lecturer.getName())
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus()));
    }

    private static LmsPlanScheduleSaveReqVO buildSaveReqVO(LmsPlanDO plan, LmsLecturerDO lecturer, LocalDateTime startTime) {
        LmsPlanScheduleSaveReqVO reqVO = new LmsPlanScheduleSaveReqVO();
        reqVO.setPlanId(plan.getId());
        reqVO.setTitle("安全实操");
        reqVO.setType(LmsPlanScheduleTypeEnum.OFFLINE.getType());
        reqVO.setRequired(true);
        reqVO.setStartTime(startTime);
        reqVO.setEndTime(startTime.plusHours(2));
        reqVO.setLecturerId(lecturer.getId());
        return reqVO;
    }

}
