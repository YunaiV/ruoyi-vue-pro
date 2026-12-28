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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class, LmsCourseServiceImpl.class, LmsEnrollmentServiceImpl.class})
public class LmsPlanServiceImplTest extends BaseDbUnitTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long DEPT_ID = 10L;

    @Resource
    private LmsPlanService planService;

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
    public void testCreatePlan_ignoreInputId() {
        // 准备：已有计划，新增时恶意带上它的编号
        LmsPlanDO exists = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(exists);
        reqVO.setName("新计划");
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        Long id = planService.createPlan(ADMIN_ID, reqVO);
        // 断言：插入新的草稿，原计划不变
        assertNotEquals(exists.getId(), id);
        LmsPlanDO plan = planMapper.selectById(id);
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), plan.getStatus());
        assertEquals(0, plan.getEnrolledCount());
        assertEquals(DEPT_ID, plan.getDeptId());
        assertEquals("新员工培训", planMapper.selectById(exists.getId()).getName());
    }

    @Test
    public void testSavePlan_trainMode() {
        // 准备参数：没有选择培训形式
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT));
        reqVO.setTrainMode(null);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用，并断言：默认为线上
        Long id = planService.createPlan(ADMIN_ID, reqVO);
        assertEquals(LmsPlanTrainModeEnum.ONLINE.getMode(), planMapper.selectById(id).getTrainMode());

        // 调用，并断言：手动修改培训形式
        reqVO.setId(id);
        reqVO.setTrainMode(LmsPlanTrainModeEnum.OFFLINE.getMode());
        planService.updatePlan(reqVO);
        assertEquals(LmsPlanTrainModeEnum.OFFLINE.getMode(), planMapper.selectById(id).getTrainMode());

        // 调用，并断言：不传培训形式时，保持不变
        reqVO.setTrainMode(null);
        planService.updatePlan(reqVO);
        assertEquals(LmsPlanTrainModeEnum.OFFLINE.getMode(), planMapper.selectById(id).getTrainMode());
    }

    @Test
    public void testPublishPlan_success() {
        // mock 数据：指定部门的草稿
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.DEPT.getType()).setScopeIds(Collections.singletonList(DEPT_ID)));
        LmsCourseDO course = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        // mock 方法
        AdminUserRespDTO student = buildUser(STUDENT_ID);
        when(adminUserApi.getUserListByDeptIds(eq(Collections.singleton(DEPT_ID)))).thenReturn(Collections.singletonList(student));

        // 调用
        planService.publishPlan(plan.getId());
        // 断言：学员入班，展开选课，占用名额
        LmsPlanDO dbPlan = planMapper.selectById(plan.getId());
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), dbPlan.getStatus());
        assertNotNull(dbPlan.getPublishTime());
        assertEquals(1, dbPlan.getEnrolledCount());
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(plan.getEndTime(), enrollments.get(0).getDeadline());
        // 断言：不能重复发布
        assertServiceException(() -> planService.publishPlan(plan.getId()), PLAN_STATUS_NOT_DRAFT);
    }

    @Test
    public void testPublishPlan_noFinishCondition() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanCourse(plan.getId(), createCourse().getId(), false, 0); // 只有选修课程

        assertServiceException(() -> planService.publishPlan(plan.getId()), PLAN_PUBLISH_NO_FINISH_CONDITION);
    }

    @Test
    public void testPublishPlan_courseNotPublished() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        createPlanCourse(plan.getId(), course.getId(), true, 0);

        assertServiceException(() -> planService.publishPlan(plan.getId()), COURSE_NOT_PUBLISHED, course.getName());
    }

    @Test
    public void testUpdatePlan_lockedField() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 发布后不允许修改课程顺序，允许修改名称
        LmsPlanSaveReqVO lockedReqVO = buildSaveReqVO(plan);
        lockedReqVO.setEnforceCourseOrder(true);
        assertServiceException(() -> planService.updatePlan(lockedReqVO), PLAN_LOCKED_FIELD);
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(plan);
        reqVO.setName("新名称");
        planService.updatePlan(reqVO);
        assertEquals("新名称", planMapper.selectById(plan.getId()).getName());
    }

    @Test
    public void testUpdatePlan_statusDenied() {
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        LmsPlanDO cancelled = createPlan(LmsPlanStatusEnum.CANCELLED);

        assertServiceException(() -> planService.updatePlan(buildSaveReqVO(finished)), PLAN_STATUS_CANNOT_UPDATE);
        assertServiceException(() -> planService.updatePlan(buildSaveReqVO(cancelled)), PLAN_STATUS_CANNOT_UPDATE);
    }

    @Test
    public void testFinishPlan_success() {
        // 准备：一人完成必修课程，一人未完成
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO course = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        createPlanUser(plan.getId(), OTHER_STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), plan.getId());
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(OTHER_STUDENT_ID, course.getId(), plan.getId());

        // 调用
        planService.finishPlan(plan.getId());
        // 断言
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(LmsPlanUserStatusEnum.FAILED.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        assertServiceException(() -> planService.finishPlan(plan.getId()), PLAN_STATUS_NOT_PUBLISHED);
        assertServiceException(() -> planService.cancelPlan(plan.getId()), PLAN_STATUS_CANNOT_CANCEL);
    }

    @Test
    public void testFinishExpiredPlans() {
        LocalDateTime now = LocalDateTime.now();
        LmsPlanDO expired = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setStartTime(now.minusDays(2)).setEndTime(now.minusDays(1)));
        LmsPlanDO running = createPlan(LmsPlanStatusEnum.PUBLISHED);

        assertEquals(1, planService.finishExpiredPlans());
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(expired.getId()).getStatus());
        assertEquals(LmsPlanStatusEnum.PUBLISHED.getStatus(), planMapper.selectById(running.getId()).getStatus());
    }

    @Test
    public void testCopyPlan() {
        // mock 数据：已发布的计划，包含一门课程与一名学员
        LmsPlanDO source = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setPublishTime(LocalDateTime.now()).setEnrolledCount(1));
        LmsCourseDO course = createCourse();
        createPlanCourse(source.getId(), course.getId(), true, 0);
        createPlanUser(source.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        // mock 方法
        when(adminUserApi.validateUser(eq(ADMIN_ID))).thenReturn(buildUser(ADMIN_ID));

        // 调用
        Long id = planService.copyPlan(ADMIN_ID, source.getId());
        // 断言：基本信息复制为草稿
        LmsPlanDO plan = planMapper.selectById(id);
        assertEquals("新员工培训-副本", plan.getName());
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), plan.getStatus());
        assertEquals(source.getId(), plan.getSourcePlanId());
        assertEquals(source.getStartTime(), plan.getStartTime());
        assertEquals(source.getEndTime(), plan.getEndTime());
        assertNull(plan.getPublishTime());
        assertEquals(0, plan.getEnrolledCount());
        // 断言：复制课程，不复制学员；原计划的课程不变
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(id);
        assertEquals(1, planCourses.size());
        assertEquals(course.getId(), planCourses.get(0).getCourseId());
        assertTrue(planCourses.get(0).getRequired());
        assertNull(getPlanUserStatus(id, STUDENT_ID));
        assertEquals(1, planCourseMapper.selectListByPlanId(source.getId()).size());
    }

    @Test
    public void testDeletePlan() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        assertServiceException(() -> planService.deletePlan(plan.getId()), PLAN_DELETE_HAS_USER);

        LmsPlanDO published = createPlan(LmsPlanStatusEnum.PUBLISHED);
        assertServiceException(() -> planService.deletePlan(published.getId()), PLAN_STATUS_NOT_DRAFT);

        LmsPlanDO empty = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanCourse(empty.getId(), createCourse().getId(), true, 0);
        planService.deletePlan(empty.getId());
        assertNull(planMapper.selectById(empty.getId()));
        assertTrue(planCourseMapper.selectListByPlanId(empty.getId()).isEmpty());
    }

    @Test
    public void testSavePlanCourseList_published() {
        // 准备：进行中的计划，学员在训
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO oldCourse = createCourse();
        LmsCourseDO newCourse = createCourse();
        createPlanCourse(plan.getId(), oldCourse.getId(), true, 0);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsPlanCourseSaveReqVO reqVO = new LmsPlanCourseSaveReqVO();
        reqVO.setPlanId(plan.getId());
        reqVO.setCourses(Arrays.asList(buildCourse(oldCourse.getId()), buildCourse(newCourse.getId())));

        // 调用
        planService.savePlanCourseList(reqVO);
        // 断言：为在训学员补建新增课程的选课
        assertEquals(2, planCourseMapper.selectListByPlanId(plan.getId()).size());
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(newCourse.getId(), enrollments.get(0).getCourseId());
        // 断言：课程重复时报错
        reqVO.setCourses(Arrays.asList(buildCourse(oldCourse.getId()), buildCourse(oldCourse.getId())));
        assertServiceException(() -> planService.savePlanCourseList(reqVO), PLAN_COURSE_DUPLICATE);
    }

    @Test
    public void testSavePlanCourseList_clearDeadline() {
        // mock 数据：课程有单独的截止时间
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsCourseDO course = createCourse();
        LocalDateTime deadline = plan.getEndTime().minusDays(1);
        LmsPlanCourseDO planCourse = createPlanCourse(plan.getId(), course.getId(), true, 0);
        planCourseMapper.updateById(new LmsPlanCourseDO().setId(planCourse.getId()).setDeadlineTime(deadline));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), plan.getId());
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId()).setDeadline(deadline));
        // 准备参数：不传截止时间
        LmsPlanCourseSaveReqVO reqVO = new LmsPlanCourseSaveReqVO();
        reqVO.setPlanId(plan.getId());
        reqVO.setCourses(Collections.singletonList(buildCourse(course.getId())));

        // 调用
        planService.savePlanCourseList(reqVO);
        // 断言：课程的截止时间置空，选课的截止时间恢复为计划结束时间
        assertNull(planCourseMapper.selectById(planCourse.getId()).getDeadlineTime());
        assertEquals(plan.getEndTime(), enrollmentMapper.selectById(enrollment.getId()).getDeadline());

        // 调用，并断言：选课的截止时间支持置空
        enrollmentMapper.updateDeadlineByPlanIdAndCourseId(plan.getId(), course.getId(), null);
        assertNull(enrollmentMapper.selectById(enrollment.getId()).getDeadline());
    }

    @Test
    public void testSavePlanCourseList_readd() {
        // mock 数据
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsCourseDO course = createCourse();
        LmsCourseDO otherCourse = createCourse();
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        LmsPlanCourseSaveReqVO reqVO = new LmsPlanCourseSaveReqVO();
        reqVO.setPlanId(plan.getId());

        // 调用，并断言：移除课程
        reqVO.setCourses(Collections.singletonList(buildCourse(otherCourse.getId())));
        planService.savePlanCourseList(reqVO);
        assertEquals(1, planCourseMapper.selectListByPlanId(plan.getId()).size());
        assertEquals(0, planCourseMapper.selectCountByCourseId(course.getId()));

        // 调用，并断言：逻辑删除后，允许再次添加同一课程
        reqVO.setCourses(Arrays.asList(buildCourse(course.getId()), buildCourse(otherCourse.getId())));
        planService.savePlanCourseList(reqVO);
        assertEquals(2, planCourseMapper.selectListByPlanId(plan.getId()).size());
        assertEquals(1, planCourseMapper.selectCountByCourseId(course.getId()));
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
        return createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L));
        return course;
    }

    private LmsPlanCourseDO createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort);
        planCourseMapper.insert(planCourse);
        return planCourse;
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

    private static LmsPlanSaveReqVO buildSaveReqVO(LmsPlanDO plan) {
        return BeanUtils.toBean(plan, LmsPlanSaveReqVO.class);
    }

    private static LmsPlanCourseSaveReqVO.Course buildCourse(Long courseId) {
        LmsPlanCourseSaveReqVO.Course course = new LmsPlanCourseSaveReqVO.Course();
        course.setCourseId(courseId);
        course.setRequired(true);
        return course;
    }

}
