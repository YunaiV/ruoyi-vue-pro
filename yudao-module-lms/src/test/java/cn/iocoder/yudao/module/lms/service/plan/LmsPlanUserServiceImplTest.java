package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsPlanUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsPlanUserServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsEnrollmentService enrollmentService;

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
        assertEquals(1, planUserService.assignPlanUsers(ADMIN_ID, buildAssignReqVO(plan)));
        assertEquals(LmsPlanUserStatusEnum.TRAINING.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertEquals(1, enrollmentMapper.selectListByUserIdAndPlanId(STUDENT_ID, plan.getId()).size());
        assertEquals(1, planMapper.selectById(plan.getId()).getEnrolledCount());
        // 已在班的学员不重复入班
        assertEquals(0, planUserService.assignPlanUsers(ADMIN_ID, buildAssignReqVO(plan)));

        // 没有部门权限的用户不能指派
        assertServiceException(() -> planUserService.assignPlanUsers(TEACHER_ID, buildAssignReqVO(plan)),
                PLAN_DEPT_DENIED, "未分配部门");
        // 草稿、已结束的计划不能指派
        LmsPlanDO draft = createPlan(LmsPlanStatusEnum.DRAFT);
        assertServiceException(() -> planUserService.assignPlanUsers(ADMIN_ID, buildAssignReqVO(draft)),
                PLAN_STATUS_NOT_PUBLISHED);
        LmsPlanDO finished = createPlan(LmsPlanStatusEnum.FINISHED);
        assertServiceException(() -> planUserService.assignPlanUsers(ADMIN_ID, buildAssignReqVO(finished)),
                PLAN_STATUS_NOT_PUBLISHED);
    }

    @Test
    public void testWithdrawEnrollment_planDenied() {
        LmsPlanDO plan = createPlan(LmsPlanStatusEnum.PUBLISHED);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), plan.getId());

        assertServiceException(() -> enrollmentService.withdrawEnrollment(ADMIN_ID, enrollment.getId()),
                ENROLLMENT_PLAN_CANNOT_WITHDRAW);
    }

    private LmsPlanDO createSelfPlan(Integer maxCount) {
        return createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setMaxCount(maxCount)
                .setScopeType(LmsPlanScopeTypeEnum.ALL.getType()).setJoinMode(LmsPlanJoinModeEnum.SELF.getMode()));
    }

    private static LmsPlanUserAssignReqVO buildAssignReqVO(LmsPlanDO plan) {
        LmsPlanUserAssignReqVO reqVO = new LmsPlanUserAssignReqVO();
        reqVO.setPlanId(plan.getId());
        reqVO.setUserIds(Collections.singletonList(STUDENT_ID));
        return reqVO;
    }

}
