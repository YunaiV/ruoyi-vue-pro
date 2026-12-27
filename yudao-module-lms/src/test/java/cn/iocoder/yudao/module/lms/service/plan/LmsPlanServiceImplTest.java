package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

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
public class LmsPlanServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsPlanService planService;

    @Test
    public void testCreatePlan_ignoreInputId() {
        // 准备：已有计划，新增时恶意带上它的编号
        LmsPlanDO exists = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(exists);
        reqVO.setName("新计划");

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
    public void testCreatePlan_deptDenied() {
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT));
        reqVO.setOwnerUserId(ADMIN_ID);

        // 只有本人权限的用户，不能创建他人负责的计划
        assertServiceException(() -> planService.createPlan(TEACHER_ID, reqVO), PLAN_DEPT_DENIED, "未分配部门");
    }

    @Test
    public void testSavePlan_trainMode() {
        // 准备参数：没有选择培训形式
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(createPlan(LmsPlanStatusEnum.DRAFT));
        reqVO.setTrainMode(null);

        // 调用，并断言：默认为线上
        Long id = planService.createPlan(ADMIN_ID, reqVO);
        assertEquals(LmsPlanTrainModeEnum.ONLINE.getMode(), planMapper.selectById(id).getTrainMode());

        // 调用，并断言：手动修改培训形式
        reqVO.setId(id);
        reqVO.setTrainMode(LmsPlanTrainModeEnum.OFFLINE.getMode());
        planService.updatePlan(ADMIN_ID, reqVO);
        assertEquals(LmsPlanTrainModeEnum.OFFLINE.getMode(), planMapper.selectById(id).getTrainMode());

        // 调用，并断言：不传培训形式时，保持不变
        reqVO.setTrainMode(null);
        planService.updatePlan(ADMIN_ID, reqVO);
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
        AdminUserRespDTO student = addUser(STUDENT_ID, "张三丰");
        when(adminUserApi.getUserListByDeptIds(eq(Collections.singleton(DEPT_ID)))).thenReturn(Collections.singletonList(student));

        // 调用
        planService.publishPlan(ADMIN_ID, plan.getId());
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
        assertServiceException(() -> planService.publishPlan(ADMIN_ID, plan.getId()), PLAN_STATUS_NOT_DRAFT);
    }

    @Test
    public void testPublishPlan_noFinishCondition() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanCourse(plan.getId(), createCourse().getId(), false, 0); // 只有选修课程

        assertServiceException(() -> planService.publishPlan(ADMIN_ID, plan.getId()), PLAN_PUBLISH_NO_FINISH_CONDITION);
    }

    @Test
    public void testPublishPlan_courseNotPublished() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        createPlanCourse(plan.getId(), course.getId(), true, 0);

        assertServiceException(() -> planService.publishPlan(ADMIN_ID, plan.getId()), COURSE_NOT_PUBLISHED, course.getName());
    }

    @Test
    public void testPublishPlan_scopeAllDenied() {
        // 不限人群的计划，发布人需要全部数据权限
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.DRAFT.getStatus())
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
        planMapper.updateById(new LmsPlanDO().setId(plan.getId()).setOwnerUserId(TEACHER_ID));
        createPlanCourse(plan.getId(), createCourse().getId(), true, 0);

        assertServiceException(() -> planService.publishPlan(TEACHER_ID, plan.getId()), PLAN_DEPT_DENIED, "全部部门");
        assertEquals(LmsPlanStatusEnum.DRAFT.getStatus(), planMapper.selectById(plan.getId()).getStatus());
    }

    @Test
    public void testUpdatePlan_lockedField() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);

        // 发布后不允许修改课程顺序，允许修改名称
        LmsPlanSaveReqVO lockedReqVO = buildSaveReqVO(plan);
        lockedReqVO.setEnforceCourseOrder(true);
        assertServiceException(() -> planService.updatePlan(ADMIN_ID, lockedReqVO), PLAN_LOCKED_FIELD, "必修课按序解锁");
        LmsPlanSaveReqVO reqVO = buildSaveReqVO(plan);
        reqVO.setName("新名称");
        planService.updatePlan(ADMIN_ID, reqVO);
        assertEquals("新名称", planMapper.selectById(plan.getId()).getName());
    }

    @Test
    public void testUpdatePlan_statusDenied() {
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        LmsPlanDO cancelled = createPlan(LmsPlanStatusEnum.CANCELLED);

        assertServiceException(() -> planService.updatePlan(ADMIN_ID, buildSaveReqVO(finished)), PLAN_STATUS_CANNOT_UPDATE);
        assertServiceException(() -> planService.updatePlan(ADMIN_ID, buildSaveReqVO(cancelled)), PLAN_STATUS_CANNOT_UPDATE);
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
        planService.finishPlan(ADMIN_ID, plan.getId());
        // 断言
        assertEquals(LmsPlanStatusEnum.FINISHED.getStatus(), planMapper.selectById(plan.getId()).getStatus());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(LmsPlanUserStatusEnum.FAILED.getStatus(), getPlanUserStatus(plan.getId(), OTHER_STUDENT_ID));
        assertServiceException(() -> planService.finishPlan(ADMIN_ID, plan.getId()), PLAN_STATUS_NOT_PUBLISHED);
        assertServiceException(() -> planService.cancelPlan(ADMIN_ID, plan.getId()), PLAN_STATUS_CANNOT_CANCEL);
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
    public void testDeletePlan() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        assertServiceException(() -> planService.deletePlan(ADMIN_ID, plan.getId()), PLAN_DELETE_HAS_USER);

        LmsPlanDO published = createPlan(LmsPlanStatusEnum.PUBLISHED);
        assertServiceException(() -> planService.deletePlan(ADMIN_ID, published.getId()), PLAN_STATUS_NOT_DRAFT);

        LmsPlanDO empty = createPlan(LmsPlanStatusEnum.DRAFT);
        createPlanCourse(empty.getId(), createCourse().getId(), true, 0);
        planService.deletePlan(ADMIN_ID, empty.getId());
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
        planService.savePlanCourseList(ADMIN_ID, reqVO);
        // 断言：为在训学员补建新增课程的选课
        assertEquals(2, planCourseMapper.selectListByPlanId(plan.getId()).size());
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId());
        assertEquals(1, enrollments.size());
        assertEquals(newCourse.getId(), enrollments.get(0).getCourseId());
        // 断言：课程重复时报错
        reqVO.setCourses(Arrays.asList(buildCourse(oldCourse.getId()), buildCourse(oldCourse.getId())));
        assertServiceException(() -> planService.savePlanCourseList(ADMIN_ID, reqVO), PLAN_COURSE_DUPLICATE);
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
        planService.savePlanCourseList(ADMIN_ID, reqVO);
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
        planService.savePlanCourseList(ADMIN_ID, reqVO);
        assertEquals(1, planCourseMapper.selectListByPlanId(plan.getId()).size());
        assertEquals(0, planCourseMapper.selectCountByCourseId(course.getId()));

        // 调用，并断言：逻辑删除后，允许再次添加同一课程
        reqVO.setCourses(Arrays.asList(buildCourse(course.getId()), buildCourse(otherCourse.getId())));
        planService.savePlanCourseList(ADMIN_ID, reqVO);
        assertEquals(2, planCourseMapper.selectListByPlanId(plan.getId()).size());
        assertEquals(1, planCourseMapper.selectCountByCourseId(course.getId()));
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
