package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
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
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class, LmsCourseServiceImpl.class, LmsEnrollmentServiceImpl.class})
public class LmsPlanServiceImplTest extends BaseDbUnitTest {

    /**
     * 管理员用户编号
     */
    private static final Long ADMIN_ID = 1L;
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

    @Resource
    private LmsPlanServiceImpl planService;

    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsPlanAttendanceService planAttendanceService;
    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsCourseLessonService courseLessonService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsLearnService learnService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsCertificateService certificateService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @Test
    public void testCreatePlan_success() {
        // 准备参数：选择分类，没有选择负责人与培训形式
        LmsPlanSaveReqVO reqVO = buildSaveReqVO().setCategoryId(2L);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        Long id = planService.createPlan(reqVO, ADMIN_ID);
        // 断言：新增草稿，默认为线上培训
        LmsPlanDO plan = planMapper.selectById(id);
        assertEquals(reqVO.getName(), plan.getName());
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), plan.getStatus());
        assertEquals(LmsPlanTrainModeEnum.ONLINE.getMode(), plan.getTrainMode());
        assertEquals(0, plan.getEnrolledCount());
        // 断言：负责人默认为创建人，归属部门取负责人的部门
        assertEquals(ADMIN_ID, plan.getOwnerUserId());
        assertEquals(DEPT_ID, plan.getDeptId());
        // 断言：默认允许延迟报名，没有协作者/助教
        assertTrue(plan.getAllowLateEnroll());
        assertTrue(plan.getAssistantUserIds().isEmpty());
        // 断言：校验了分类与证书模板
        verify(categoryService).validateCategoryEnabled(eq(2L));
        verify(certificateTemplateService).validateCertificateTemplate(eq(0L));
    }

    @Test
    public void testCreatePlan_assistantUserIds() {
        // 准备参数：不允许延迟报名，协作者/助教包含重复的编号
        LmsPlanSaveReqVO reqVO = buildSaveReqVO().setAllowLateEnroll(false).setAssistantUserIds(Arrays.asList(2L, 3L, 2L));
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        Long id = planService.createPlan(reqVO, ADMIN_ID);
        // 断言：保存延迟报名开关，协作者/助教去重
        LmsPlanDO plan = planMapper.selectById(id);
        assertFalse(plan.getAllowLateEnroll());
        assertEquals(Arrays.asList(2L, 3L), plan.getAssistantUserIds());
        // 断言：校验了协作者/助教
        verify(adminUserApi).validateUserList(eq(Arrays.asList(2L, 3L, 2L)));
    }

    @Test
    public void testUpdatePlan_allowLateEnrollAndAssistantUserIds() {
        // mock 数据：进行中的计划
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        // 准备参数
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用：发布后关闭延迟报名，并设置协作者/助教，包含重复的编号
        planService.updatePlan(reqVO.setAllowLateEnroll(false).setAssistantUserIds(Arrays.asList(3L, 4L, 3L)));
        // 断言：发布后允许修改，协作者/助教去重
        LmsPlanDO dbPlan = planMapper.selectById(plan.getId());
        assertFalse(dbPlan.getAllowLateEnroll());
        assertEquals(Arrays.asList(3L, 4L), dbPlan.getAssistantUserIds());
        verify(adminUserApi).validateUserList(eq(Arrays.asList(3L, 4L, 3L)));

        // 调用：不传延迟报名开关与协作者/助教
        planService.updatePlan(reqVO.setAllowLateEnroll(null).setAssistantUserIds(null));
        // 断言：恢复默认允许延迟报名，清空协作者/助教
        dbPlan = planMapper.selectById(plan.getId());
        assertTrue(dbPlan.getAllowLateEnroll());
        assertTrue(dbPlan.getAssistantUserIds().isEmpty());
    }

    @Test
    public void testUpdatePlan_success() {
        // mock 数据：进行中的计划，设置了报名截止时间
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setEnrollEndTime(now.plusDays(1)));
        // 准备参数：修改名称，清空报名截止时间
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan).setName("新名称").setEnrollEndTime(null);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        planService.updatePlan(reqVO);
        // 断言
        LmsPlanDO dbPlan = planMapper.selectById(plan.getId());
        assertEquals("新名称", dbPlan.getName());
        assertNull(dbPlan.getEnrollEndTime());
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), dbPlan.getStatus());
    }

    @Test
    public void testUpdatePlan_trainMode() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        // 准备参数
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用：修改培训形式
        planService.updatePlan(reqVO.setTrainMode(LmsPlanTrainModeEnum.OFFLINE.getMode()));
        // 断言：培训形式更新
        assertEquals(LmsPlanTrainModeEnum.OFFLINE.getMode(), planMapper.selectById(plan.getId()).getTrainMode());

        // 调用：不传培训形式
        planService.updatePlan(reqVO.setTrainMode(null));
        // 断言：培训形式保持不变
        assertEquals(LmsPlanTrainModeEnum.OFFLINE.getMode(), planMapper.selectById(plan.getId()).getTrainMode());
    }

    @Test
    public void testUpdatePlan_lockedField() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        // 准备参数：修改课程顺序限制
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan).setName("新名称").setEnforceCourseOrder(true);

        // 调用，并断言异常
        assertServiceException(() -> planService.updatePlan(reqVO), PLAN_LOCKED_FIELD);
        // 断言：计划未变
        LmsPlanDO dbPlan = planMapper.selectById(plan.getId());
        assertEquals(plan.getName(), dbPlan.getName());
        assertFalse(dbPlan.getEnforceCourseOrder());
    }

    @Test
    public void testUpdatePlan_shortenEndTime() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        // 准备参数：缩短结束时间
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan).setEndTime(plan.getEndTime().minusDays(1));

        // 调用，并断言异常：发布后只允许延长结束时间
        assertServiceException(() -> planService.updatePlan(reqVO), PLAN_LOCKED_FIELD);
        // 断言：结束时间未变
        assertEquals(plan.getEndTime(), planMapper.selectById(plan.getId()).getEndTime());
    }

    @Test
    public void testUpdatePlan_extendEndTime() {
        // mock 数据：进行中的计划，一门课程没有单独的截止时间，另一门课程有单独的截止时间
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO course = createCourse();
        LmsCourseDO deadlineCourse = createCourse();
        LocalDateTime deadline = plan.getEndTime().minusDays(1);
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        Long deadlinePlanCourseId = createPlanCourse(plan.getId(), deadlineCourse.getId(), true, 1).getId();
        planCourseMapper.updateById(new LmsPlanCourseDO().setId(deadlinePlanCourseId).setDeadlineTime(deadline));
        Long enrollmentId = createEnrollment(STUDENT_ID, course.getId(), plan.getId(), LmsEnrollmentStatusEnum.NOT_STARTED).getId();
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollmentId).setDeadline(plan.getEndTime()));
        Long deadlineEnrollmentId = createEnrollment(STUDENT_ID, deadlineCourse.getId(), plan.getId(),
                LmsEnrollmentStatusEnum.NOT_STARTED).getId();
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(deadlineEnrollmentId).setDeadline(deadline));
        // 准备参数：延长结束时间
        LocalDateTime endTime = plan.getEndTime().plusDays(3);
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan).setEndTime(endTime);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        planService.updatePlan(reqVO);
        // 断言：计划结束时间延长
        assertEquals(endTime, planMapper.selectById(plan.getId()).getEndTime());
        // 断言：没有单独截止时间的选课同步延长，有单独截止时间的选课不变
        assertEquals(endTime, enrollmentMapper.selectById(enrollmentId).getDeadline());
        assertEquals(deadline, enrollmentMapper.selectById(deadlineEnrollmentId).getDeadline());
    }

    @Test
    public void testUpdatePlan_maxCountLessThanEnrolled() {
        // mock 数据：已有 2 人入班
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setEnrolledCount(2));
        // 准备参数
        LmsPlanSaveReqVO reqVO = buildUpdateReqVO(plan).setMaxCount(1);

        // 调用，并断言异常
        assertServiceException(() -> planService.updatePlan(reqVO), PLAN_MAX_COUNT_LESS_THAN_ENROLLED);
        // 断言：名额上限未变
        assertEquals(plan.getMaxCount(), planMapper.selectById(plan.getId()).getMaxCount());
    }

    @Test
    public void testUpdatePlan_statusDenied() {
        // mock 数据
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        LmsPlanDO cancelled = createPlan(LmsPlanStatusEnum.CANCELLED);
        // 准备参数
        LmsPlanSaveReqVO finishedReqVO = buildUpdateReqVO(finished).setName("新名称");
        LmsPlanSaveReqVO cancelledReqVO = buildUpdateReqVO(cancelled).setName("新名称");

        // 调用，并断言异常：已结束、已取消的计划不能修改
        assertServiceException(() -> planService.updatePlan(finishedReqVO), PLAN_STATUS_CANNOT_UPDATE);
        assertServiceException(() -> planService.updatePlan(cancelledReqVO), PLAN_STATUS_CANNOT_UPDATE);
        // 断言：计划未变
        assertEquals(finished.getName(), planMapper.selectById(finished.getId()).getName());
        assertEquals(cancelled.getName(), planMapper.selectById(cancelled.getId()).getName());
    }

    @Test
    public void testPublishPlan_success() {
        // mock 数据：指定部门的草稿
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.DEPT.getType()).setScopeIds(Collections.singletonList(DEPT_ID)));
        LmsCourseDO course = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        // mock 方法
        when(adminUserApi.getUserListByDeptIds(eq(Collections.singleton(DEPT_ID))))
                .thenReturn(Collections.singletonList(buildUser(STUDENT_ID)));

        // 调用
        planService.publishPlan(plan.getId());
        // 断言：计划已发布，并占用名额
        LmsPlanDO dbPlan = planMapper.selectById(plan.getId());
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), dbPlan.getStatus());
        assertNotNull(dbPlan.getPublishTime());
        assertEquals(1, dbPlan.getEnrolledCount());
        // 断言：学员入班，并展开选课
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(course.getId(), enrollments.get(0).getCourseId());
        assertEquals(plan.getEndTime(), enrollments.get(0).getDeadline());
        // 断言：校验了证书模板
        verify(certificateTemplateService).validateCertificateTemplate(eq(plan.getCertificateTemplateId()));
    }

    @Test
    public void testPublishPlan_notDraft() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);

        // 调用，并断言异常
        assertServiceException(() -> planService.publishPlan(plan.getId()), PLAN_STATUS_NOT_DRAFT);
        // 断言：没有重复写入发布时间
        assertNull(planMapper.selectById(plan.getId()).getPublishTime());
    }

    @Test
    public void testPublishPlan_noFinishCondition() {
        // mock 数据：只有选修课程
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanCourse(plan.getId(), createCourse().getId(), false, 0);

        // 调用，并断言异常
        assertServiceException(() -> planService.publishPlan(plan.getId()), PLAN_PUBLISH_NO_FINISH_CONDITION);
        // 断言：计划仍为草稿
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testPublishPlan_courseNotPublished() {
        // mock 数据：课程已下架
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsCourseDO course = createCourse(LmsCourseStatusEnum.OFFLINE);
        createPlanCourse(plan.getId(), course.getId(), true, 0);

        // 调用，并断言异常
        assertServiceException(() -> planService.publishPlan(plan.getId()), COURSE_NOT_PUBLISHED, course.getName());
        // 断言：计划仍为草稿
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testFinishPlan_success() {
        // mock 数据：一人完成必修课程，一人未完成
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO course = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        createPlanUser(plan.getId(), STUDENT_ID);
        createPlanUser(plan.getId(), OTHER_STUDENT_ID);
        createEnrollment(STUDENT_ID, course.getId(), plan.getId(), LmsEnrollmentStatusEnum.FINISHED);
        createEnrollment(OTHER_STUDENT_ID, course.getId(), plan.getId(), LmsEnrollmentStatusEnum.NOT_STARTED);

        // 调用
        planService.finishPlan(plan.getId());
        // 断言：计划已结束，并结算学员
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(LmsPlanUserStatusEnum.FAILED.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
    }

    @Test
    public void testFinishPlan_notPublished() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);

        // 调用，并断言异常
        assertServiceException(() -> planService.finishPlan(plan.getId()), PLAN_STATUS_NOT_PUBLISHED);
        // 断言：计划仍为草稿
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testFinishExpiredPlans() {
        // mock 数据：一个已到期，一个未到期
        LocalDateTime now = LocalDateTime.now();
        LmsPlanDO expired = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.minusDays(2)).setEndTime(now.minusDays(1)));
        LmsPlanDO running = createPlan(LmsPlanStatusEnum.PUBLISHED);

        // 调用
        int count = planService.finishExpiredPlans();
        // 断言：只结束到期的计划
        assertEquals(1, count);
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(expired.getId()).getStatus());
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), planMapper.selectById(running.getId()).getStatus());
    }

    @Test
    public void testSendStartRemindPlans() {
        // mock 数据：① 24 小时内开班且未提醒；② 已提醒；③ 3 天后开班；④ 已开班
        LocalDateTime now = LocalDateTime.now();
        LmsPlanDO plan01 = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.plusHours(12)));
        LmsPlanDO plan02 = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.plusHours(12)).setRemindSent(true));
        LmsPlanDO plan03 = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.plusDays(3)));
        LmsPlanDO plan04 = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.minusHours(1)));
        // mock 数据：仅计划① 的学员为 STUDENT_ID，其余计划为 OTHER_STUDENT_ID
        createPlanUser(plan01.getId(), STUDENT_ID);
        createPlanUser(plan02.getId(), OTHER_STUDENT_ID);
        createPlanUser(plan03.getId(), OTHER_STUDENT_ID);
        createPlanUser(plan04.getId(), OTHER_STUDENT_ID);

        // 调用
        int count = planService.sendStartRemindPlans();
        // 断言：只提醒计划①，并标记已提醒
        assertEquals(1, count);
        assertTrue(planMapper.selectById(plan01.getId()).getRemindSent());
        assertTrue(planMapper.selectById(plan02.getId()).getRemindSent());
        assertFalse(planMapper.selectById(plan03.getId()).getRemindSent());
        assertFalse(planMapper.selectById(plan04.getId()).getRemindSent());
        // 断言：仅对计划① 的学员发送 1 次开班提醒
        verify(notifyMessageSendApi, times(1)).sendSingleMessageToAdmin(any());
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(reqDTO -> STUDENT_ID.equals(reqDTO.getUserId())
                && LmsNotifyTemplateConstants.PLAN_START_REMIND.equals(reqDTO.getTemplateCode())));

        // 调用：再次执行
        int secondCount = planService.sendStartRemindPlans();
        // 断言：幂等，不重复提醒
        assertEquals(0, secondCount);
        verify(notifyMessageSendApi, times(1)).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testFinishExpiredPlan_notExpired() {
        // mock 数据：计划已被延期
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);

        // 调用
        boolean finished = planService.finishExpiredPlan(plan.getId());
        // 断言：不结算
        assertFalse(finished);
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testCancelPlan_success() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);

        // 调用
        planService.cancelPlan(plan.getId());
        // 断言
        assertEquals(LmsPlanStatusEnum.CANCELLED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testCancelPlan_finished() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.FINISHED);

        // 调用，并断言异常
        assertServiceException(() -> planService.cancelPlan(plan.getId()), PLAN_STATUS_CANNOT_CANCEL);
        // 断言：计划仍为已结束
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testCopyPlan() {
        // mock 数据：已发布的计划，不允许延迟报名，有协作者/助教，包含一门课程与一名学员
        LmsPlanDO source = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setPublishTime(LocalDateTime.now()).setEnrolledCount(1).setRemindSent(true)
                .setAllowLateEnroll(false).setAssistantUserIds(Arrays.asList(2L, 3L)));
        LmsCourseDO course = createCourse();
        createPlanCourse(source.getId(), course.getId(), true, 0);
        createPlanUser(source.getId(), STUDENT_ID);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        Long id = planService.copyPlan(source.getId(), ADMIN_ID);
        // 断言：基本信息复制为草稿
        LmsPlanDO plan = planMapper.selectById(id);
        assertEquals("新员工培训-副本", plan.getName());
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), plan.getStatus());
        assertEquals(source.getId(), plan.getSourcePlanId());
        assertEquals(source.getStartTime(), plan.getStartTime());
        assertEquals(source.getEndTime(), plan.getEndTime());
        assertNull(plan.getPublishTime());
        assertEquals(0, plan.getEnrolledCount());
        assertFalse(plan.getRemindSent());
        // 断言：保留延迟报名开关与协作者/助教
        assertFalse(plan.getAllowLateEnroll());
        assertEquals(Arrays.asList(2L, 3L), plan.getAssistantUserIds());
        // 断言：复制课程，不复制学员；原计划的课程不变
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(id);
        assertEquals(1, planCourses.size());
        assertEquals(course.getId(), planCourses.get(0).getCourseId());
        assertTrue(planCourses.get(0).getRequired());
        assertNull(getPlanUserStatus(id, STUDENT_ID));
        assertEquals(1, planCourseMapper.selectListByPlanId(source.getId()).size());
    }

    @Test
    public void testDeletePlan_success() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long id = createPlan(LmsPlanStatusEnum.DRAFT).getId();
        createPlanCourse(id, course.getId(), true, 0);
        Long otherId = createPlan(LmsPlanStatusEnum.DRAFT).getId();
        createPlanCourse(otherId, course.getId(), true, 0);

        // 调用
        planService.deletePlan(id);
        // 断言：计划、课程与排课被删除
        assertNull(planMapper.selectById(id));
        assertTrue(planCourseMapper.selectListByPlanId(id).isEmpty());
        verify(planScheduleService).deleteScheduleListByPlanId(eq(id));
        // 断言：其他计划不受影响
        assertNotNull(planMapper.selectById(otherId));
        assertEquals(1, planCourseMapper.selectListByPlanId(otherId).size());
    }

    @Test
    public void testDeletePlan_hasUser() {
        // mock 数据
        Long id = createPlan(LmsPlanStatusEnum.DRAFT).getId();
        createPlanUser(id, STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> planService.deletePlan(id), PLAN_DELETE_HAS_USER);
        // 断言：计划未被删除
        assertNotNull(planMapper.selectById(id));
    }

    @Test
    public void testDeletePlan_published() {
        // mock 数据
        Long id = createPlan(LmsPlanStatusEnum.PUBLISHED).getId();

        // 调用，并断言异常
        assertServiceException(() -> planService.deletePlan(id), PLAN_STATUS_NOT_DRAFT);
        // 断言：计划未被删除
        assertNotNull(planMapper.selectById(id));
    }

    @Test
    public void testUpdatePlanCourseList_published() {
        // mock 数据：进行中的计划，学员在训
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO oldCourse = createCourse();
        LmsCourseDO newCourse = createCourse();
        createPlanCourse(plan.getId(), oldCourse.getId(), true, 0);
        createPlanUser(plan.getId(), STUDENT_ID);
        // 准备参数
        LmsPlanCourseSaveReqVO reqVO = buildCourseSaveReqVO(plan.getId(), oldCourse.getId(), newCourse.getId());

        // 调用
        planService.updatePlanCourseList(reqVO);
        // 断言：课程按传入顺序保存
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(plan.getId());
        assertEquals(Arrays.asList(oldCourse.getId(), newCourse.getId()), convertList(planCourses, LmsPlanCourseDO::getCourseId));
        // 断言：为在训学员补建新增课程的选课
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(Collections.singletonList(newCourse.getId()), convertList(enrollments, LmsEnrollmentDO::getCourseId));
    }

    @Test
    public void testUpdatePlanCourseList_clearDeadline() {
        // mock 数据：课程有单独的截止时间
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO course = createCourse();
        LocalDateTime deadline = plan.getEndTime().minusDays(1);
        Long planCourseId = createPlanCourse(plan.getId(), course.getId(), true, 0).getId();
        planCourseMapper.updateById(new LmsPlanCourseDO().setId(planCourseId).setDeadlineTime(deadline));
        Long enrollmentId = createEnrollment(STUDENT_ID, course.getId(), plan.getId(), LmsEnrollmentStatusEnum.NOT_STARTED).getId();
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollmentId).setDeadline(deadline));
        // 准备参数：不传截止时间
        LmsPlanCourseSaveReqVO reqVO = buildCourseSaveReqVO(plan.getId(), course.getId());

        // 调用
        planService.updatePlanCourseList(reqVO);
        // 断言：课程的截止时间置空，选课的截止时间恢复为计划结束时间
        assertNull(planCourseMapper.selectById(planCourseId).getDeadlineTime());
        assertEquals(plan.getEndTime(), enrollmentMapper.selectById(enrollmentId).getDeadline());
    }

    @Test
    public void testUpdatePlanCourseList_readd() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsCourseDO course = createCourse();
        LmsCourseDO otherCourse = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);

        // 调用：移除课程
        planService.updatePlanCourseList(buildCourseSaveReqVO(plan.getId(), otherCourse.getId()));
        // 断言：只保留另一门课程
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(plan.getId());
        assertEquals(Collections.singletonList(otherCourse.getId()), convertList(planCourses, LmsPlanCourseDO::getCourseId));

        // 调用：再次添加已移除的课程
        planService.updatePlanCourseList(buildCourseSaveReqVO(plan.getId(), course.getId(), otherCourse.getId()));
        // 断言：逻辑删除后，允许再次添加同一课程
        planCourses = planCourseMapper.selectListByPlanId(plan.getId());
        assertEquals(Arrays.asList(course.getId(), otherCourse.getId()), convertList(planCourses, LmsPlanCourseDO::getCourseId));
    }

    @Test
    public void testUpdatePlanCourseList_statusDenied() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.FINISHED);
        LmsCourseDO course = createCourse();
        // 准备参数
        LmsPlanCourseSaveReqVO reqVO = buildCourseSaveReqVO(plan.getId(), course.getId());

        // 调用，并断言异常
        assertServiceException(() -> planService.updatePlanCourseList(reqVO), PLAN_STATUS_CANNOT_UPDATE);
        // 断言：没有写入课程
        assertTrue(planCourseMapper.selectListByPlanId(plan.getId()).isEmpty());
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        return createPlan(new LmsPlanDO().setStatus(status.getStatus()));
    }

    private LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan.setName("新员工培训").setOwnerUserId(ADMIN_ID).setDeptId(DEPT_ID).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        if (plan.getStartTime() == null) {
            plan.setStartTime(now.minusDays(1));
        }
        if (plan.getEndTime() == null) {
            plan.setEndTime(now.plusDays(7));
        }
        if (plan.getScopeType() == null) {
            plan.setScopeType(LmsPlanScopeTypeEnum.USER.getType());
        }
        planMapper.insert(plan);
        return planMapper.selectById(plan.getId()); // 重新查询，带上数据库的默认值
    }

    private LmsCourseDO createCourse() {
        return createCourse(LmsCourseStatusEnum.PUBLISHED);
    }

    private LmsCourseDO createCourse(LmsCourseStatusEnum status) {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L)).setStatus(status.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private LmsPlanCourseDO createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort);
        planCourseMapper.insert(planCourse);
        return planCourse;
    }

    private void createPlanUser(Long planId, Long userId) {
        planUserMapper.insert(new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(LmsPlanUserStatusEnum.TRAINING.getStatus())
                .setEnrollTime(LocalDateTime.now()));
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

    private static LmsPlanSaveReqVO buildSaveReqVO() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return new LmsPlanSaveReqVO().setName("新员工培训").setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()).setScopeType(LmsPlanScopeTypeEnum.USER.getType())
                .setMaxCount(0).setEnforceCourseOrder(false).setCertificateTemplateId(0L).setCertificateValidDays(0);
    }

    private static LmsPlanSaveReqVO buildUpdateReqVO(LmsPlanDO plan) {
        return BeanUtils.toBean(plan, LmsPlanSaveReqVO.class);
    }

    private static LmsPlanCourseSaveReqVO buildCourseSaveReqVO(Long planId, Long... courseIds) {
        return new LmsPlanCourseSaveReqVO().setPlanId(planId).setCourses(convertList(Arrays.asList(courseIds),
                courseId -> new LmsPlanCourseSaveReqVO.Course().setCourseId(courseId).setRequired(true)));
    }

}
