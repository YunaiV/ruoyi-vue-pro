package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsPlanScheduleServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsPlanScheduleServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsPlanScheduleService scheduleService;

    @Test
    public void testCreateSchedule_success() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);

        Long id = scheduleService.createSchedule(ADMIN_ID, buildSaveReqVO(plan, lecturer, LocalDateTime.now().plusDays(1)));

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
        Long id = scheduleService.createSchedule(ADMIN_ID, reqVO);
        assertEquals("1", scheduleMapper.selectById(id).getLivePlatform());

        // 调用：清空直播平台
        reqVO.setId(id);
        reqVO.setLivePlatform(null);
        scheduleService.updateSchedule(ADMIN_ID, reqVO);
        // 断言
        assertEquals("", scheduleMapper.selectById(id).getLivePlatform());
    }

    @Test
    public void testCreateSchedule_lecturerConflict() {
        // 准备：讲师在进行中的计划已有排课
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);
        createSchedule(createPlan(LmsPlanStatusEnum.PUBLISHED).getId(), lecturer, startTime);
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);

        assertServiceException(() -> scheduleService.createSchedule(ADMIN_ID, buildSaveReqVO(plan, lecturer, startTime.plusHours(1))),
                SCHEDULE_LECTURER_CONFLICT, lecturer.getName(), "线下授课");
        // 时间首尾相接不算冲突
        assertNotNull(scheduleService.createSchedule(ADMIN_ID, buildSaveReqVO(plan, lecturer, startTime.plusHours(2))));
    }

    @Test
    public void testCreateSchedule_invalid() {
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LocalDateTime startTime = LocalDateTime.now().plusDays(1);

        // 已结束的计划不能排课
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        assertServiceException(() -> scheduleService.createSchedule(ADMIN_ID, buildSaveReqVO(finished, lecturer, startTime)),
                PLAN_STATUS_CANNOT_UPDATE);
        // 结束时间早于开始时间
        LmsPlanScheduleSaveReqVO reqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT), lecturer, startTime);
        reqVO.setEndTime(startTime.minusHours(1));
        assertServiceException(() -> scheduleService.createSchedule(ADMIN_ID, reqVO), SCHEDULE_TIME_INVALID);
        // 课程不在计划内
        LmsPlanScheduleSaveReqVO courseReqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT), lecturer, startTime);
        courseReqVO.setCourseId(createCourse().getId());
        assertServiceException(() -> scheduleService.createSchedule(ADMIN_ID, courseReqVO), SCHEDULE_COURSE_NOT_IN_PLAN);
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
