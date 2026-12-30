package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentFunnelReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentMatrixPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRiskPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUpdateDeadlineReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentRiskTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentFunnelRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentMatrixRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentRiskRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserRankRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonRecordStatRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsEnrollmentServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsEnrollmentServiceImpl.class, LmsCourseServiceImpl.class,
        LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class})
public class LmsEnrollmentServiceImplTest extends BaseDbUnitTest {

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
    private static final Long OTHER_DEPT_ID = 11L;
    /**
     * 培训计划编号
     */
    private static final Long PLAN_ID = 30L;

    @Resource
    private LmsEnrollmentServiceImpl enrollmentService;

    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsLearnService learnService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsCertificateService certificateService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testJoinCourse_success() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO());
        // mock 方法
        mockUserDept();

        // 调用
        Long id = enrollmentService.joinCourse(course.getId(), STUDENT_ID);
        // 断言
        LmsEnrollmentDO enrollment = enrollmentMapper.selectById(id);
        assertEquals(STUDENT_ID, enrollment.getUserId());
        assertEquals(DEPT_ID, enrollment.getDeptId());
        assertEquals(course.getId(), enrollment.getCourseId());
        assertEquals(LmsEnrollmentDO.PLAN_ID_NONE, enrollment.getPlanId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), enrollment.getStatus());
        // 断言：增加课程学习人次
        assertEquals(1, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testJoinCourse_studentCount() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO());
        // mock 方法
        mockUserDept();

        // 调用：选课
        Long id = enrollmentService.joinCourse(course.getId(), STUDENT_ID);
        // 断言：学习人次加 1
        assertEquals(1, courseMapper.selectById(course.getId()).getStudentCount());

        // 调用：退课
        enrollmentService.withdrawEnrollment(id);
        // 断言：学习人次减 1
        assertEquals(0, courseMapper.selectById(course.getId()).getStudentCount());

        // 调用：重新选课
        enrollmentService.joinCourse(course.getId(), STUDENT_ID);
        // 断言：学习人次加 1
        assertEquals(1, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testJoinCourse_upcoming() {
        // mock 数据：即将上线预告的课程，未到上架时间
        LmsCourseDO course = createCourse(new LmsCourseDO().setUpcoming(true)
                .setPublishTime(LocalDateTime.now().plusDays(1)));
        LmsCourseDO nullTimeCourse = createCourse(new LmsCourseDO().setUpcoming(true)); // 未设置上架时间

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), PORTAL_COURSE_UPCOMING);
        assertServiceException(() -> enrollmentService.joinCourse(nullTimeCourse.getId(), STUDENT_ID), PORTAL_COURSE_UPCOMING);
        // 断言：没有新增选课，学习人次不变
        assertEquals(0, enrollmentMapper.selectCount());
        assertEquals(0, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testJoinCourse_scheduled() {
        // mock 数据：定时上架的课程，未到上架时间
        LmsCourseDO course = createCourse(new LmsCourseDO().setPublishTime(LocalDateTime.now().plusDays(1)));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), PORTAL_COURSE_NOT_OPEN);
        // 断言：没有新增选课
        assertEquals(0, enrollmentMapper.selectCount());
    }

    @Test
    public void testJoinCourse_notPublished() {
        // mock 数据：已下架的课程
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), PORTAL_COURSE_NOT_OPEN);
        // 断言：没有新增选课
        assertEquals(0, enrollmentMapper.selectCount());
    }

    @Test
    public void testJoinCourse_disableSelfLearning() {
        // mock 数据：关闭自主选课的课程
        LmsCourseDO course = createCourse(new LmsCourseDO().setDisableSelfLearning(true));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), PORTAL_COURSE_NOT_OPEN);
        // 断言：没有新增选课
        assertEquals(0, enrollmentMapper.selectCount());
    }

    @Test
    public void testJoinCourse_outOfScope() {
        // mock 数据：仅其他部门可见的课程
        LmsCourseDO course = createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(OTHER_DEPT_ID)));
        // mock 方法
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), PORTAL_COURSE_OUT_OF_SCOPE);
        // 断言：没有新增选课
        assertEquals(0, enrollmentMapper.selectCount());
    }

    @Test
    public void testJoinCourse_exists() {
        // mock 数据：已选过该课程，正在学习
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCourse(course.getId(), STUDENT_ID), ENROLLMENT_ALREADY_EXISTS);
        // 断言：没有新增选课，原选课状态未变，学习人次不变
        assertEquals(1, enrollmentMapper.selectCount());
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.LEARNING, enrollment.getId());
        assertEquals(0, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testJoinCourse_rejoin() {
        // mock 数据：两门已退课的课程，一门没有学习过，一门学习过
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseDO learnedCourse = createCourse(new LmsCourseDO());
        LocalDateTime withdrawTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()).setWithdrawTime(withdrawTime));
        LmsEnrollmentDO learnedEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(learnedCourse.getId())
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()).setWithdrawTime(withdrawTime)
                .setStartTime(withdrawTime.minusDays(1)));
        // mock 方法
        mockUserDept();

        // 调用
        Long id = enrollmentService.joinCourse(course.getId(), STUDENT_ID);
        Long learnedId = enrollmentService.joinCourse(learnedCourse.getId(), STUDENT_ID);
        // 断言：复用原选课，并清空退课时间
        assertEquals(enrollment.getId(), id);
        assertEquals(learnedEnrollment.getId(), learnedId);
        assertEquals(2, enrollmentMapper.selectCount());
        assertNull(enrollmentMapper.selectById(id).getWithdrawTime());
        assertNull(enrollmentMapper.selectById(learnedId).getWithdrawTime());
        // 断言：没有学习过的恢复为未开始，学习过的恢复为学习中
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.NOT_STARTED, id);
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.LEARNING, learnedId);
        // 断言：重新选课计入学习人次
        assertEquals(1, courseMapper.selectById(course.getId()).getStudentCount());
        assertEquals(1, courseMapper.selectById(learnedCourse.getId()).getStudentCount());
    }

    @Test
    public void testJoinCoursePreview() {
        // mock 数据：已下架的课程，本人已有自主选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()));

        // 调用
        Long id = enrollmentService.joinCoursePreview(course.getId(), STUDENT_ID);
        // 断言：新增试学选课，与自主选课互不冲突
        assertNotEquals(enrollment.getId(), id);
        LmsEnrollmentDO preview = enrollmentMapper.selectById(id);
        assertEquals(STUDENT_ID, preview.getUserId());
        assertEquals(0L, preview.getDeptId());
        assertEquals(course.getId(), preview.getCourseId());
        assertEquals(LmsEnrollmentDO.PLAN_ID_PREVIEW, preview.getPlanId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), preview.getStatus());

        // 调用：再次试学
        Long secondId = enrollmentService.joinCoursePreview(course.getId(), STUDENT_ID);
        // 断言：复用原试学选课，自主选课不受影响
        assertEquals(id, secondId);
        assertEquals(2, enrollmentMapper.selectCount());
        assertEquals(LmsEnrollmentDO.PLAN_ID_NONE, enrollmentMapper.selectById(enrollment.getId()).getPlanId());
        // 断言：试学不计入学习人次
        assertEquals(0, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testJoinCoursePreview_courseNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.joinCoursePreview(1024L, STUDENT_ID), COURSE_NOT_EXISTS);
        // 断言：没有新增选课
        assertEquals(0, enrollmentMapper.selectCount());
    }

    @Test
    public void testResetCoursePreview() {
        // mock 数据：同一课程已完成的试学选课与自主选课
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        updateEnrollmentLearned(preview.getId());
        updateEnrollmentLearned(enrollment.getId());

        // 调用
        enrollmentService.resetCoursePreview(course.getId(), STUDENT_ID);
        // 断言：删除试学课时与作业记录
        verify(learnService).deletePreviewLessonRecordsByEnrollmentId(eq(preview.getId()));
        verify(learnService, never()).deletePreviewLessonRecordsByEnrollmentId(eq(enrollment.getId()));
        // 断言：试学选课的状态、进度与学习时间被重置
        LmsEnrollmentDO dbPreview = enrollmentMapper.selectById(preview.getId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), dbPreview.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(dbPreview.getProgress()));
        assertEquals(0, dbPreview.getFinishedLessonCount());
        assertEquals(0, dbPreview.getEffectiveDuration());
        assertNull(dbPreview.getLastLessonId());
        assertNull(dbPreview.getStartTime());
        assertNull(dbPreview.getLastStudyTime());
        assertNull(dbPreview.getFinishTime());
        // 断言：自主选课不受影响
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbEnrollment.getStatus());
        assertEquals(1L, dbEnrollment.getLastLessonId());
        assertNotNull(dbEnrollment.getFinishTime());
        // 断言：重置试学不影响学习人次
        assertEquals(0, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testResetCoursePreview_none() {
        // mock 数据：只有自主选课，没有试学选课
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        enrollmentService.resetCoursePreview(course.getId(), STUDENT_ID);
        // 断言：幂等返回，不删除记录，自主选课不受影响
        verify(learnService, never()).deletePreviewLessonRecordsByEnrollmentId(any());
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.FINISHED, enrollment.getId());
    }

    @Test
    public void testPreviewEnrollment_excluded() {
        // mock 数据：同一课程、同一学员与部门的已完成自主选课与已完成试学选课
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LocalDateTime time = LocalDateTime.of(2026, 12, 20, 10, 0);
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(time);
        enrollment.setCreateTime(time);
        createEnrollment(enrollment);
        LmsEnrollmentDO preview = new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(time);
        preview.setCreateTime(time);
        createEnrollment(preview);

        // 调用，并断言：选课分页、我的课程只返回自主选课
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getEnrollmentPage(new LmsEnrollmentPageReqVO());
        assertEquals(Collections.singletonList(enrollment.getId()), convertList(pageResult.getList(), LmsEnrollmentDO::getId));
        pageResult = enrollmentService.getMyEnrollmentPage(new LmsPortalMyCoursePageReqVO(), STUDENT_ID);
        assertEquals(Collections.singletonList(enrollment.getId()), convertList(pageResult.getList(), LmsEnrollmentDO::getId));
        assertEquals(Collections.singletonMap(course.getId(), enrollment.getId()),
                enrollmentService.getActiveEnrollmentIdMap(STUDENT_ID, Collections.singletonList(course.getId())));

        // 调用，并断言：课程选课计数与首页统计不含试学选课
        assertEquals(1L, enrollmentService.getEnrollmentCountByCourseId(course.getId()));
        List<LmsEnrollmentGroupStatRespBO> deptStats = enrollmentService.getEnrollmentCountGroupByDeptId();
        assertEquals(1, deptStats.size());
        assertEquals(1L, deptStats.get(0).getTotal());
        List<LmsEnrollmentGroupStatRespBO> courseStats = enrollmentService.getTopEnrollmentCountGroupByCourseId(10);
        assertEquals(1, courseStats.size());
        assertEquals(1L, courseStats.get(0).getTotal());
        assertEquals(Collections.singletonMap(time.toLocalDate(), 1L),
                enrollmentService.getEnrollmentFinishCountMapGroupByDate(time.minusDays(1)));
        assertEquals(Collections.singletonMap(time.toLocalDate(), 1L),
                enrollmentService.getEnrollmentCreateCountMapGroupByDate(time.minusDays(1)));
    }

    @Test
    public void testCreatePlanEnrollments() {
        // mock 数据：计划内的第一门课程已退课
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .setWithdrawTime(LocalDateTime.of(2026, 12, 20, 10, 0)));
        // 准备参数：第一门课程有单独的截止时间
        LocalDateTime endTime = LocalDateTime.of(2026, 12, 31, 18, 0);
        LocalDateTime deadlineTime = LocalDateTime.of(2026, 12, 25, 18, 0);
        LmsPlanDO plan = new LmsPlanDO().setId(PLAN_ID).setEndTime(endTime);
        List<LmsPlanCourseDO> planCourses = Arrays.asList(
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(1L).setDeadlineTime(deadlineTime),
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(2L));

        // 调用
        enrollmentService.createPlanEnrollments(plan, planCourses, Collections.singletonMap(STUDENT_ID, DEPT_ID));
        // 断言：已退课的选课原行复活，使用课程的截止时间
        assertEquals(2, enrollmentMapper.selectCount());
        LmsEnrollmentDO first = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(STUDENT_ID, 1L, PLAN_ID);
        assertEquals(withdrawn.getId(), first.getId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), first.getStatus());
        assertEquals(deadlineTime, first.getDeadline());
        assertNull(first.getWithdrawTime());
        // 断言：新增的选课，使用计划的结束时间
        LmsEnrollmentDO second = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(STUDENT_ID, 2L, PLAN_ID);
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), second.getStatus());
        assertEquals(DEPT_ID, second.getDeptId());
        assertEquals(endTime, second.getDeadline());
    }

    @Test
    public void testCreatePlanEnrollments_studentCount() {
        // mock 数据：第一门课程已有学习人次，学员已退课、另一学员学习中；第二门课程没有选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setStudentCount(5));
        LmsCourseDO otherCourse = createCourse(new LmsCourseDO());
        createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId()).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        // 准备参数
        LmsPlanDO plan = new LmsPlanDO().setId(PLAN_ID).setEndTime(LocalDateTime.of(2026, 12, 31, 18, 0));
        List<LmsPlanCourseDO> planCourses = Arrays.asList(
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(course.getId()),
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(otherCourse.getId()));
        Map<Long, Long> userDeptMap = new HashMap<>();
        userDeptMap.put(STUDENT_ID, DEPT_ID);
        userDeptMap.put(OTHER_STUDENT_ID, DEPT_ID);

        // 调用
        enrollmentService.createPlanEnrollments(plan, planCourses, userDeptMap);
        // 断言：第一门课程只计入复活的选课，已有的有效选课不重复计入
        assertEquals(6, courseMapper.selectById(course.getId()).getStudentCount());
        // 断言：第二门课程计入两条新增的选课
        assertEquals(2, courseMapper.selectById(otherCourse.getId()).getStudentCount());
    }

    @Test
    public void testWithdrawPlanEnrollments_studentCount() {
        // mock 数据：计划内一门未开始、一门已完成
        LmsCourseDO course = createCourse(new LmsCourseDO().setStudentCount(3));
        LmsCourseDO finishedCourse = createCourse(new LmsCourseDO().setStudentCount(3));
        createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID));
        createEnrollment(new LmsEnrollmentDO().setCourseId(finishedCourse.getId()).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        enrollmentService.withdrawPlanEnrollments(PLAN_ID, STUDENT_ID);
        // 断言：只有实际退课的课程减少学习人次
        assertEquals(2, courseMapper.selectById(course.getId()).getStudentCount());
        assertEquals(3, courseMapper.selectById(finishedCourse.getId()).getStudentCount());
    }

    @Test
    public void testWithdrawPlanEnrollments() {
        // mock 数据：计划内一门未开始、一门已完成，以及其他学员、其他计划的选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID));
        LmsEnrollmentDO finished = createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO otherUser = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID)
                .setCourseId(1L).setPlanId(PLAN_ID));
        LmsEnrollmentDO otherPlan = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID + 1));

        // 调用
        enrollmentService.withdrawPlanEnrollments(PLAN_ID, STUDENT_ID);
        // 断言：只退未完成的选课
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.WITHDRAWN, enrollment.getId());
        assertNotNull(enrollmentMapper.selectById(enrollment.getId()).getWithdrawTime());
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.FINISHED, finished.getId());
        // 断言：其他学员与其他计划不受影响
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.NOT_STARTED, otherUser.getId());
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.NOT_STARTED, otherPlan.getId());
    }

    @Test
    public void testWithdrawEnrollment_success() {
        // mock 数据
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L));

        // 调用
        enrollmentService.withdrawEnrollment(enrollment.getId());
        // 断言
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.WITHDRAWN, enrollment.getId());
        assertNotNull(enrollmentMapper.selectById(enrollment.getId()).getWithdrawTime());
    }

    @Test
    public void testWithdrawEnrollment_plan() {
        // mock 数据：培训计划内的选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.withdrawEnrollment(enrollment.getId()), ENROLLMENT_PLAN_CANNOT_WITHDRAW);
        // 断言：选课状态未变
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.NOT_STARTED, enrollment.getId());
    }

    @Test
    public void testWithdrawEnrollment_finished() {
        // mock 数据：已完成的选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.withdrawEnrollment(enrollment.getId()), ENROLLMENT_CANNOT_WITHDRAW);
        // 断言：选课状态未变
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.FINISHED, enrollment.getId());
    }

    @Test
    public void testUpdateEnrollmentListDeadlineByPlanIdAndCourseId_clear() {
        // mock 数据：计划课程的未完成选课、已完成选课，以及其他课程的选课
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 31, 18, 0);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID)
                .setDeadline(deadline));
        LmsEnrollmentDO finished = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L)
                .setPlanId(PLAN_ID).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setDeadline(deadline));
        LmsEnrollmentDO otherCourse = createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setPlanId(PLAN_ID)
                .setDeadline(deadline));

        // 调用
        enrollmentService.updateEnrollmentListDeadlineByPlanIdAndCourseId(PLAN_ID, 1L, null);
        // 断言：清空未完成选课的截止时间
        assertNull(enrollmentMapper.selectById(enrollment.getId()).getDeadline());
        // 断言：已完成的选课、其他课程的选课不受影响
        assertEquals(deadline, enrollmentMapper.selectById(finished.getId()).getDeadline());
        assertEquals(deadline, enrollmentMapper.selectById(otherCourse.getId()).getDeadline());
    }

    @Test
    public void testAssignCourseUsers() {
        // mock 数据：课程已有学习人次；学员已退课（学习过）、另一学员学习中；第三名学员只有计划选课
        Long thirdStudentId = 102L;
        LmsCourseDO course = createCourse(new LmsCourseDO().setStudentCount(3));
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setDeptId(0L)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .setWithdrawTime(LocalDateTime.of(2026, 12, 20, 10, 0))
                .setStartTime(LocalDateTime.of(2026, 12, 18, 10, 0)));
        LmsEnrollmentDO learning = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO planEnrollment = createEnrollment(new LmsEnrollmentDO().setUserId(thirdStudentId).setCourseId(course.getId())
                .setPlanId(PLAN_ID));
        // mock 方法
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        userMap.put(STUDENT_ID, new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID));
        userMap.put(OTHER_STUDENT_ID, new AdminUserRespDTO().setId(OTHER_STUDENT_ID).setDeptId(DEPT_ID));
        userMap.put(thirdStudentId, new AdminUserRespDTO().setId(thirdStudentId).setDeptId(OTHER_DEPT_ID));
        when(adminUserApi.getUserMap(any())).thenReturn(userMap);
        // 准备参数：重复的学员只指派一次
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 31, 18, 0);
        LmsEnrollmentAssignReqVO reqVO = new LmsEnrollmentAssignReqVO().setCourseId(course.getId())
                .setUserIds(Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID, thirdStudentId, thirdStudentId)).setDeadline(deadline);

        // 调用
        Integer addedCount = enrollmentService.assignCourseUsers(reqVO);
        // 断言：复活一条、新增一条
        assertEquals(2, addedCount);
        assertEquals(4, enrollmentMapper.selectCount());
        verify(adminUserApi).validateUserList(eq(new HashSet<>(Arrays.asList(STUDENT_ID, OTHER_STUDENT_ID, thirdStudentId))));
        // 断言：已退课的原行复活，恢复为学习中，并更新部门与截止时间
        LmsEnrollmentDO dbWithdrawn = enrollmentMapper.selectById(withdrawn.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbWithdrawn.getStatus());
        assertNull(dbWithdrawn.getWithdrawTime());
        assertEquals(DEPT_ID, dbWithdrawn.getDeptId());
        assertEquals(deadline, dbWithdrawn.getDeadline());
        // 断言：已有有效选课的跳过，不修改截止时间
        LmsEnrollmentDO dbLearning = enrollmentMapper.selectById(learning.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbLearning.getStatus());
        assertNull(dbLearning.getDeadline());
        // 断言：只有计划选课的学员，新增自主选课；计划选课不受影响
        LmsEnrollmentDO created = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(thirdStudentId, course.getId(),
                LmsEnrollmentDO.PLAN_ID_NONE);
        assertNotEquals(planEnrollment.getId(), created.getId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), created.getStatus());
        assertEquals(OTHER_DEPT_ID, created.getDeptId());
        assertEquals(deadline, created.getDeadline());
        assertEquals(PLAN_ID, enrollmentMapper.selectById(planEnrollment.getId()).getPlanId());
        // 断言：学习人次只计入新增与复活的选课
        assertEquals(5, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testAssignCourseUsers_courseNotPublished() {
        // mock 数据：已下架的课程
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        // 准备参数
        LmsEnrollmentAssignReqVO reqVO = new LmsEnrollmentAssignReqVO().setCourseId(course.getId())
                .setUserIds(Collections.singletonList(STUDENT_ID));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.assignCourseUsers(reqVO), COURSE_NOT_PUBLISHED, course.getName());
        // 断言：没有新增选课，也没有校验学员
        assertEquals(0, enrollmentMapper.selectCount());
        verify(adminUserApi, never()).validateUserList(any());
    }

    @Test
    public void testUpdateEnrollmentDeadline() {
        // mock 数据：未完成的选课
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 31, 18, 0);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setDeadline(deadline));
        // 准备参数
        LocalDateTime newDeadline = deadline.plusDays(7);

        // 调用
        enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO().setId(enrollment.getId())
                .setDeadline(newDeadline));
        // 断言：截止时间被修改
        assertEquals(newDeadline, enrollmentMapper.selectById(enrollment.getId()).getDeadline());

        // 调用：截止时间为空
        enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO().setId(enrollment.getId()));
        // 断言：截止时间被清空
        assertNull(enrollmentMapper.selectById(enrollment.getId()).getDeadline());
    }

    @Test
    public void testUpdateEnrollmentDeadline_invalid() {
        // mock 数据：已完成的选课、已退课的选课、学员视角试学的选课
        LocalDateTime deadline = LocalDateTime.of(2026, 12, 31, 18, 0);
        LmsEnrollmentDO finished = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setDeadline(deadline));
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setCourseId(2L)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()).setDeadline(deadline));
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setDeadline(deadline));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO()
                .setId(finished.getId())), ENROLLMENT_CANNOT_UPDATE_DEADLINE);
        assertServiceException(() -> enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO()
                .setId(withdrawn.getId())), ENROLLMENT_CANNOT_UPDATE_DEADLINE);
        assertServiceException(() -> enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO()
                .setId(preview.getId())), ENROLLMENT_NOT_EXISTS);
        assertServiceException(() -> enrollmentService.updateEnrollmentDeadline(new LmsEnrollmentUpdateDeadlineReqVO()
                .setId(1024L)), ENROLLMENT_NOT_EXISTS);
        // 断言：截止时间都未变
        assertEquals(deadline, enrollmentMapper.selectById(finished.getId()).getDeadline());
        assertEquals(deadline, enrollmentMapper.selectById(withdrawn.getId()).getDeadline());
        assertEquals(deadline, enrollmentMapper.selectById(preview.getId()).getDeadline());
    }

    @Test
    public void testResetEnrollments() {
        // mock 数据：已完成的自主选课、学习中的计划选课、已退课的选课、学员视角试学的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setStudentCount(3));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO planEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        updateEnrollmentLearned(enrollment.getId());
        updateEnrollmentLearned(planEnrollment.getId());
        updateEnrollmentLearned(preview.getId());
        // mock 数据：已完成的自主选课已确认合规承诺、已签字核验
        LocalDateTime signTime = LocalDateTime.of(2026, 12, 21, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId()).setAcknowledgeTime(signTime)
                .setSignOffUserId(1L).setSignOffTime(signTime));

        // 调用：包含重复与不存在的编号
        Integer resetCount = enrollmentService.resetEnrollments(Arrays.asList(enrollment.getId(), planEnrollment.getId(),
                withdrawn.getId(), preview.getId(), enrollment.getId(), 1024L));
        // 断言：只重置自主选课与计划选课
        assertEquals(2, resetCount);
        verify(learnService).deleteLessonRecordsByEnrollmentId(eq(enrollment.getId()), eq(LmsEnrollmentDO.PLAN_ID_NONE));
        verify(learnService).deleteLessonRecordsByEnrollmentId(eq(planEnrollment.getId()), eq(PLAN_ID));
        verify(learnService, never()).deleteLessonRecordsByEnrollmentId(eq(withdrawn.getId()), any());
        verify(learnService, never()).deleteLessonRecordsByEnrollmentId(eq(preview.getId()), any());
        // 断言：选课的状态、进度与学习时间被重置
        for (Long id : Arrays.asList(enrollment.getId(), planEnrollment.getId())) {
            LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(id);
            assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), dbEnrollment.getStatus());
            assertEquals(0, BigDecimal.ZERO.compareTo(dbEnrollment.getProgress()));
            assertEquals(0, dbEnrollment.getFinishedLessonCount());
            assertEquals(0, dbEnrollment.getEffectiveDuration());
            assertNull(dbEnrollment.getLastLessonId());
            assertNull(dbEnrollment.getStartTime());
            assertNull(dbEnrollment.getLastStudyTime());
            assertNull(dbEnrollment.getFinishTime());
            assertNull(dbEnrollment.getAcknowledgeTime());
            assertNull(dbEnrollment.getSignOffUserId());
            assertNull(dbEnrollment.getSignOffTime());
        }
        // 断言：重算计划学员的进度
        verify(planUserService).recalculatePlanUser(eq(PLAN_ID), eq(STUDENT_ID));
        // 断言：已退课与试学的选课不受影响
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.WITHDRAWN, withdrawn.getId());
        LmsEnrollmentDO dbPreview = enrollmentMapper.selectById(preview.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbPreview.getStatus());
        assertEquals(1L, dbPreview.getLastLessonId());
        // 断言：重置不影响学习人次
        assertEquals(3, courseMapper.selectById(course.getId()).getStudentCount());
    }

    @Test
    public void testRefreshEnrollmentProgressAfterReset() {
        // mock 数据：两个课时的课程；已完成的自主选课只剩一个已完成的课时记录，已完成的计划选课两个课时记录都在
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        LmsCourseLessonDO otherLesson = createLesson(course.getId(), 2);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO planEnrollment = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID)
                .setCourseId(course.getId()).setPlanId(PLAN_ID).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        updateEnrollmentLearned(enrollment.getId());
        updateEnrollmentLearned(planEnrollment.getId());
        // mock 方法
        when(learnService.getLessonRecordListByEnrollmentId(eq(enrollment.getId()))).thenReturn(Collections.singletonList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true).setEffectiveDuration(60)));
        when(learnService.getLessonRecordListByEnrollmentId(eq(planEnrollment.getId()))).thenReturn(Arrays.asList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true).setEffectiveDuration(60),
                new LmsLessonRecordDO().setLessonId(otherLesson.getId()).setFinished(true).setEffectiveDuration(30)));

        // 调用
        enrollmentService.refreshEnrollmentProgressAfterReset(enrollment.getId());
        // 断言：未全部完成，回退为学习中，并清空完成时间
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbEnrollment.getStatus());
        assertEquals(0, new BigDecimal("50").compareTo(dbEnrollment.getProgress()));
        assertEquals(1, dbEnrollment.getFinishedLessonCount());
        assertEquals(60, dbEnrollment.getEffectiveDuration());
        assertNull(dbEnrollment.getFinishTime());

        // 调用：计划选课
        enrollmentService.refreshEnrollmentProgressAfterReset(planEnrollment.getId());
        // 断言：仍全部完成，保留原完成时间
        LmsEnrollmentDO dbPlanEnrollment = enrollmentMapper.selectById(planEnrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbPlanEnrollment.getStatus());
        assertEquals(0, new BigDecimal("100").compareTo(dbPlanEnrollment.getProgress()));
        assertEquals(2, dbPlanEnrollment.getFinishedLessonCount());
        assertEquals(90, dbPlanEnrollment.getEffectiveDuration());
        assertEquals(LocalDateTime.of(2026, 12, 20, 10, 0), dbPlanEnrollment.getFinishTime());
        // 断言：重算计划学员的进度，不重复结算学分与证书
        verify(planUserService).recalculatePlanUser(eq(PLAN_ID), eq(OTHER_STUDENT_ID));
        verify(creditRecordService, never()).createCourseCreditRecord(any());
        verify(certificateService, never()).issueCourseCertificate(any());
    }

    @Test
    public void testRefreshEnrollmentProgressAfterReset_noRecord() {
        // mock 数据：学习中的选课，课时记录已全部删除
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        updateEnrollmentLearned(enrollment.getId());

        // 调用
        enrollmentService.refreshEnrollmentProgressAfterReset(enrollment.getId());
        // 断言：恢复为未学习
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), dbEnrollment.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(dbEnrollment.getProgress()));
        assertEquals(0, dbEnrollment.getFinishedLessonCount());
        assertEquals(0, dbEnrollment.getEffectiveDuration());
        assertNull(dbEnrollment.getLastLessonId());
        assertNull(dbEnrollment.getStartTime());
        assertNull(dbEnrollment.getFinishTime());
    }

    @Test
    public void testRefreshEnrollmentProgressAfterReset_skip() {
        // mock 数据：已退课的选课、学员视角试学的选课
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        updateEnrollmentLearned(preview.getId());

        // 调用
        enrollmentService.refreshEnrollmentProgressAfterReset(withdrawn.getId());
        enrollmentService.refreshEnrollmentProgressAfterReset(preview.getId());
        enrollmentService.refreshEnrollmentProgressAfterReset(1024L);
        // 断言：不处理，也不查询课时记录
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.WITHDRAWN, withdrawn.getId());
        LmsEnrollmentDO dbPreview = enrollmentMapper.selectById(preview.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbPreview.getStatus());
        assertEquals(1L, dbPreview.getLastLessonId());
        verify(learnService, never()).getLessonRecordListByEnrollmentId(any());
    }

    @Test
    public void testRefreshEnrollmentProgress_learning() {
        // mock 数据：三个课时的计划课程，已完成一个课时
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        createLesson(course.getId(), 2);
        createLesson(course.getId(), 3);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID));
        // mock 方法
        when(learnService.getLessonRecordListByEnrollmentId(eq(enrollment.getId()))).thenReturn(Collections.singletonList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true).setEffectiveDuration(60)));

        // 调用
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), lesson.getId());
        // 断言：更新进度与最近学习信息
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbEnrollment.getStatus());
        assertEquals(0, new BigDecimal("33.33").compareTo(dbEnrollment.getProgress()));
        assertEquals(1, dbEnrollment.getFinishedLessonCount());
        assertEquals(60, dbEnrollment.getEffectiveDuration());
        assertEquals(lesson.getId(), dbEnrollment.getLastLessonId());
        assertNotNull(dbEnrollment.getStartTime());
        assertNull(dbEnrollment.getFinishTime());
        // 断言：重算计划学员的进度，但不结算学分与证书
        verify(planUserService).recalculatePlanUser(eq(PLAN_ID), eq(STUDENT_ID));
        verify(creditRecordService, never()).createCourseCreditRecord(eq(enrollment.getId()));
        verify(certificateService, never()).issueCourseCertificate(eq(enrollment.getId()));
    }

    @Test
    public void testRefreshEnrollmentProgress_finished() {
        // mock 数据：自主选课，只有一个课时，且已完成
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()));
        // mock 方法
        when(learnService.getLessonRecordListByEnrollmentId(eq(enrollment.getId()))).thenReturn(Collections.singletonList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true)));

        // 调用
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), lesson.getId());
        // 断言：选课完成
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbEnrollment.getStatus());
        assertEquals(0, new BigDecimal("100").compareTo(dbEnrollment.getProgress()));
        assertNotNull(dbEnrollment.getFinishTime());
        // 断言：结算学分与证书
        verify(creditRecordService).createCourseCreditRecord(eq(enrollment.getId()));
        verify(certificateService).issueCourseCertificate(eq(enrollment.getId()));
    }

    @Test
    public void testRefreshEnrollmentProgress_preview() {
        // mock 数据：学员视角试学，只有一个课时，且已完成
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW));
        // mock 方法
        when(learnService.getLessonRecordListByEnrollmentId(eq(preview.getId()))).thenReturn(Collections.singletonList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true)));

        // 调用
        enrollmentService.refreshEnrollmentProgress(preview.getId(), lesson.getId());
        // 断言：试学选课完成
        LmsEnrollmentDO dbPreview = enrollmentMapper.selectById(preview.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbPreview.getStatus());
        assertEquals(0, new BigDecimal("100").compareTo(dbPreview.getProgress()));
        // 断言：不入账学分、不颁发证书，也不重算培训计划
        verify(creditRecordService, never()).createCourseCreditRecord(any());
        verify(certificateService, never()).issueCourseCertificate(any());
        verify(planUserService, never()).recalculatePlanUser(any(), any());
    }

    @Test
    public void testRefreshEnrollmentProgress_withdrawn() {
        // mock 数据：已退课的选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));

        // 调用
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), 1L);
        // 断言：不再刷新
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus(), dbEnrollment.getStatus());
        assertNull(dbEnrollment.getLastStudyTime());
    }

    @Test
    public void testRefreshEnrollmentListProgressByCourseId() {
        // mock 数据：两条学习中、一条未开始的选课
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        LmsEnrollmentDO failed = createEnrollment(new LmsEnrollmentDO().setUserId(STUDENT_ID).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO notStarted = createEnrollment(new LmsEnrollmentDO().setUserId(102L).setCourseId(course.getId()));
        // mock 方法：第一条选课刷新失败
        when(learnService.getLessonRecordListByEnrollmentId(eq(failed.getId()))).thenThrow(new IllegalStateException("模拟刷新失败"));
        when(learnService.getLessonRecordListByEnrollmentId(eq(enrollment.getId()))).thenReturn(Collections.singletonList(
                new LmsLessonRecordDO().setLessonId(lesson.getId()).setFinished(true)));

        // 调用
        enrollmentService.refreshEnrollmentListProgressByCourseId(course.getId());
        // 断言：单条失败，不影响其他选课
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.LEARNING, failed.getId());
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.FINISHED, enrollment.getId());
        // 断言：未开始的选课不刷新
        assertEnrollmentStatus(LmsEnrollmentStatusEnum.NOT_STARTED, notStarted.getId());
        verify(learnService, never()).getLessonRecordListByEnrollmentId(eq(notStarted.getId()));
    }

    @Test
    public void testGetSelfEnrollmentIdMap() {
        // mock 数据：自主选课、已退课、计划选课，以及其他学员的选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L).setPlanId(PLAN_ID));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(4L));

        // 调用
        Map<Long, Long> enrollmentIdMap = enrollmentService.getSelfEnrollmentIdMap(STUDENT_ID, Arrays.asList(1L, 2L, 3L, 4L));
        // 断言：只返回本人有效的自主选课
        assertEquals(Collections.singletonMap(1L, enrollment.getId()), enrollmentIdMap);
    }

    @Test
    public void testGetActiveEnrollmentIdMap() {
        // mock 数据：课程 1 同时有计划选课与自主选课；课程 2 只有计划选课；课程 3 已退课；课程 4 为他人的选课
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID));
        LmsEnrollmentDO selfEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L));
        LmsEnrollmentDO planEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(4L));

        // 调用
        Map<Long, Long> enrollmentIdMap = enrollmentService.getActiveEnrollmentIdMap(STUDENT_ID, Arrays.asList(1L, 2L, 3L, 4L));
        // 断言：自主选课优先，只有计划选课时返回计划选课，不包含已退课与他人的选课
        assertEquals(2, enrollmentIdMap.size());
        assertEquals(selfEnrollment.getId(), enrollmentIdMap.get(1L));
        assertEquals(planEnrollment.getId(), enrollmentIdMap.get(2L));

        // 调用，并断言：课程编号为空时返回空 Map
        assertTrue(enrollmentService.getActiveEnrollmentIdMap(STUDENT_ID, Collections.emptyList()).isEmpty());
    }

    @Test
    public void testGetMyEnrollmentPage() {
        // mock 数据：一条满足全部条件的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setName("安全生产"));
        LmsCourseDO otherName = createCourse(new LmsCourseDO().setName("新员工入职"));
        LmsCourseDO otherStatus = createCourse(new LmsCourseDO().setName("安全规范"));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()));
        // mock 数据：学员不匹配
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId()));
        // mock 数据：课程名称不匹配
        createEnrollment(new LmsEnrollmentDO().setCourseId(otherName.getId()));
        // mock 数据：状态不匹配
        createEnrollment(new LmsEnrollmentDO().setCourseId(otherStatus.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        // 准备参数
        LmsPortalMyCoursePageReqVO reqVO = new LmsPortalMyCoursePageReqVO().setName("安全")
                .setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());

        // 调用
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getMyEnrollmentPage(reqVO, STUDENT_ID);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(enrollment.getId()), convertList(pageResult.getList(), LmsEnrollmentDO::getId));
    }

    @Test
    public void testGetEnrollmentPage_userIdAndFinishTime() {
        // mock 数据：一条满足全部条件的选课
        LocalDateTime finishTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(finishTime));
        // mock 数据：学员不匹配
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(finishTime));
        // mock 数据：完课时间不在范围内
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(finishTime.minusDays(10)));
        // mock 数据：未完课
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L));
        // 准备参数
        LmsEnrollmentPageReqVO reqVO = new LmsEnrollmentPageReqVO().setUserId(STUDENT_ID)
                .setFinishTime(new LocalDateTime[]{finishTime.minusDays(1), finishTime.plusDays(1)});

        // 调用
        PageResult<LmsEnrollmentDO> pageResult = enrollmentService.getEnrollmentPage(reqVO);
        // 断言：只返回该学员在范围内完课的选课
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(enrollment.getId()), convertList(pageResult.getList(), LmsEnrollmentDO::getId));
    }

    @Test
    public void testGetEnrollmentMatrixPage_deptAndNickname() {
        // mock 数据：两门学习人次相同的热门课程、一门冷门课程，以及一门学习人次最多但已下架的课程
        LmsCourseDO hotCourse = createCourse(new LmsCourseDO().setStudentCount(5));
        LmsCourseDO otherHotCourse = createCourse(new LmsCourseDO().setStudentCount(5));
        LmsCourseDO coldCourse = createCourse(new LmsCourseDO().setStudentCount(1));
        createCourse(new LmsCourseDO().setStudentCount(100).setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        // mock 数据：学员 101 学习中一门、完成一门；学员 100 学习中一门；学员 102 没有选课
        LmsEnrollmentDO learning = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID)
                .setCourseId(otherHotCourse.getId()).setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO finished = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID)
                .setCourseId(coldCourse.getId()).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO otherDeptLearning = createEnrollment(new LmsEnrollmentDO().setUserId(STUDENT_ID).setDeptId(OTHER_DEPT_ID)
                .setCourseId(hotCourse.getId()).setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        updateEnrollmentProgress(learning.getId(), "50", 1);
        updateEnrollmentProgress(finished.getId(), "100", 2);
        updateEnrollmentProgress(otherDeptLearning.getId(), "20", 1);
        // mock 方法：子部门；部门下的学员包含昵称不匹配的、已禁用的
        when(deptApi.getChildDeptList(eq(DEPT_ID))).thenReturn(Collections.singletonList(new DeptRespDTO().setId(OTHER_DEPT_ID)));
        when(adminUserApi.getUserListByDeptIds(eq(new HashSet<>(Arrays.asList(DEPT_ID, OTHER_DEPT_ID))))).thenReturn(Arrays.asList(
                buildUser(STUDENT_ID, "张三", OTHER_DEPT_ID, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(102L, "张五", DEPT_ID, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(OTHER_STUDENT_ID, "张四", DEPT_ID, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(103L, "李四", DEPT_ID, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(104L, "张六", DEPT_ID, CommonStatusEnum.DISABLE.getStatus())));
        // 准备参数：第一页，每页 2 名学员
        LmsEnrollmentMatrixPageReqVO reqVO = new LmsEnrollmentMatrixPageReqVO().setDeptId(DEPT_ID).setNickname("张");
        reqVO.setPageNo(1);
        reqVO.setPageSize(2);

        // 调用
        LmsEnrollmentMatrixRespBO matrix = enrollmentService.getEnrollmentMatrixPage(reqVO);
        // 断言：默认取已发布的热门课程，按学习人次、编号倒序
        assertEquals(Arrays.asList(otherHotCourse.getId(), hotCourse.getId(), coldCourse.getId()),
                convertList(matrix.getCourses(), LmsCourseDO::getId));
        // 断言：只包含启用且昵称匹配的学员，按部门、编号排序后分页
        assertEquals(3L, matrix.getTotal());
        assertEquals(2, matrix.getList().size());
        assertEquals(Arrays.asList(OTHER_STUDENT_ID, 102L), convertList(matrix.getList(), LmsEnrollmentMatrixRespBO.Row::getUserId));
        // 断言：学员 101 已选两门、完成一门，平均进度为两门的平均值
        LmsEnrollmentMatrixRespBO.Row row = matrix.getList().get(0);
        assertEquals("张四", row.getNickname());
        assertEquals(DEPT_ID, row.getDeptId());
        assertEquals(2, row.getEnrolledCourseCount());
        assertEquals(1, row.getFinishedCourseCount());
        assertEquals(0, new BigDecimal("75").compareTo(row.getAvgProgress()));
        assertEquals(2, row.getEnrollmentMap().size());
        assertEquals(learning.getId(), row.getEnrollmentMap().get(otherHotCourse.getId()).getId());
        assertEquals(finished.getId(), row.getEnrollmentMap().get(coldCourse.getId()).getId());
        // 断言：学员 102 没有选课，平均进度为 0
        LmsEnrollmentMatrixRespBO.Row emptyRow = matrix.getList().get(1);
        assertEquals(0, emptyRow.getEnrolledCourseCount());
        assertEquals(0, emptyRow.getFinishedCourseCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(emptyRow.getAvgProgress()));
        assertTrue(emptyRow.getEnrollmentMap().isEmpty());

        // 准备参数：第二页
        reqVO.setPageNo(2);

        // 调用
        LmsEnrollmentMatrixRespBO secondMatrix = enrollmentService.getEnrollmentMatrixPage(reqVO);
        // 断言：子部门的学员排在后面
        assertEquals(3L, secondMatrix.getTotal());
        assertEquals(1, secondMatrix.getList().size());
        LmsEnrollmentMatrixRespBO.Row otherDeptRow = secondMatrix.getList().get(0);
        assertEquals(STUDENT_ID, otherDeptRow.getUserId());
        assertEquals(OTHER_DEPT_ID, otherDeptRow.getDeptId());
        assertEquals(1, otherDeptRow.getEnrolledCourseCount());
        assertEquals(0, new BigDecimal("20").compareTo(otherDeptRow.getAvgProgress()));
        assertEquals(otherDeptLearning.getId(), otherDeptRow.getEnrollmentMap().get(hotCourse.getId()).getId());
    }

    @Test
    public void testGetEnrollmentMatrixPage_courseIds() {
        // mock 数据：两门课程，一门已下架
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseDO offlineCourse = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus()));
        // mock 数据：已下架的课程有自主选课与计划选课，以及进度更高的试学选课
        LmsEnrollmentDO selfEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(offlineCourse.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO planEnrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(offlineCourse.getId()).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO preview = createEnrollment(new LmsEnrollmentDO().setCourseId(offlineCourse.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        updateEnrollmentProgress(selfEnrollment.getId(), "20", 1);
        updateEnrollmentProgress(planEnrollment.getId(), "33.33", 1);
        updateEnrollmentProgress(preview.getId(), "100", 3);
        // mock 数据：另一课程有两条进度相同的选课，以及进度更高的已退课选课
        LmsEnrollmentDO selfNotStarted = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()));
        LmsEnrollmentDO planNotStarted = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID));
        LmsEnrollmentDO withdrawn = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()).setPlanId(PLAN_ID + 1)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        updateEnrollmentProgress(withdrawn.getId(), "90", 2);
        // mock 方法：全部启用的学员，学员 100 没有部门
        when(adminUserApi.getUserListByStatus(eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(Arrays.asList(
                buildUser(STUDENT_ID, "张三", null, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(OTHER_STUDENT_ID, "李四", DEPT_ID, CommonStatusEnum.ENABLE.getStatus())));
        // 准备参数：指定课程，包含重复与不存在的课程；不分页
        LmsEnrollmentMatrixPageReqVO reqVO = new LmsEnrollmentMatrixPageReqVO()
                .setCourseIds(Arrays.asList(offlineCourse.getId(), course.getId(), offlineCourse.getId(), 1024L));
        reqVO.setPageSize(PageParam.PAGE_SIZE_NONE);

        // 调用
        LmsEnrollmentMatrixRespBO matrix = enrollmentService.getEnrollmentMatrixPage(reqVO);
        // 断言：按请求顺序展示课程，去重并过滤不存在的课程
        assertEquals(Arrays.asList(offlineCourse.getId(), course.getId()), convertList(matrix.getCourses(), LmsCourseDO::getId));
        // 断言：没有部门的学员排在后面
        assertEquals(2L, matrix.getTotal());
        assertEquals(2, matrix.getList().size());
        assertEquals(Arrays.asList(OTHER_STUDENT_ID, STUDENT_ID), convertList(matrix.getList(), LmsEnrollmentMatrixRespBO.Row::getUserId));
        // 断言：同一课程取进度最优的选课；进度相同时取编号大的；不含试学与退课
        LmsEnrollmentMatrixRespBO.Row row = matrix.getList().get(1);
        assertEquals(2, row.getEnrollmentMap().size());
        assertEquals(planEnrollment.getId(), row.getEnrollmentMap().get(offlineCourse.getId()).getId());
        assertEquals(planNotStarted.getId(), row.getEnrollmentMap().get(course.getId()).getId());
        assertNotEquals(selfNotStarted.getId(), row.getEnrollmentMap().get(course.getId()).getId());
        // 断言：平均进度保留 2 位小数，向下取整
        assertEquals(2, row.getEnrolledCourseCount());
        assertEquals(0, row.getFinishedCourseCount());
        assertEquals(0, new BigDecimal("16.66").compareTo(row.getAvgProgress()));
        // 断言：没有选课的学员
        assertTrue(matrix.getList().get(0).getEnrollmentMap().isEmpty());
    }

    @Test
    public void testGetEnrollmentMatrixPage_empty() {
        // mock 数据：一门已发布课程，学员 100 已选课
        LmsCourseDO course = createCourse(new LmsCourseDO());
        createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId()));
        // 准备参数：部门下没有学员
        LmsEnrollmentMatrixPageReqVO reqVO = new LmsEnrollmentMatrixPageReqVO().setDeptId(OTHER_DEPT_ID);

        // 调用
        LmsEnrollmentMatrixRespBO matrix = enrollmentService.getEnrollmentMatrixPage(reqVO);
        // 断言：没有学员行，课程仍然返回
        assertEquals(0L, matrix.getTotal());
        assertTrue(matrix.getList().isEmpty());
        assertEquals(Collections.singletonList(course.getId()), convertList(matrix.getCourses(), LmsCourseDO::getId));

        // mock 方法：按昵称查询到启用与禁用的学员
        when(adminUserApi.getUserListByNickname(eq("张"))).thenReturn(Arrays.asList(
                buildUser(STUDENT_ID, "张三", DEPT_ID, CommonStatusEnum.ENABLE.getStatus()),
                buildUser(OTHER_STUDENT_ID, "张四", DEPT_ID, CommonStatusEnum.DISABLE.getStatus())));
        // 准备参数：指定的课程都不存在
        LmsEnrollmentMatrixPageReqVO noCourseReqVO = new LmsEnrollmentMatrixPageReqVO().setNickname("张")
                .setCourseIds(Collections.singletonList(1024L));

        // 调用
        LmsEnrollmentMatrixRespBO noCourseMatrix = enrollmentService.getEnrollmentMatrixPage(noCourseReqVO);
        // 断言：没有课程列，学员行没有选课
        assertTrue(noCourseMatrix.getCourses().isEmpty());
        assertEquals(1L, noCourseMatrix.getTotal());
        assertEquals(1, noCourseMatrix.getList().size());
        LmsEnrollmentMatrixRespBO.Row row = noCourseMatrix.getList().get(0);
        assertEquals(STUDENT_ID, row.getUserId());
        assertEquals(0, row.getEnrolledCourseCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(row.getAvgProgress()));
        assertTrue(row.getEnrollmentMap().isEmpty());
    }

    @Test
    public void testGetEnrollmentUserSummary() {
        // mock 数据：学员已完成、学习中、未开始的选课
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setEffectiveDuration(100));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()).setEffectiveDuration(50));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L).setEffectiveDuration(0));
        // mock 数据：已退课、试学的选课，以及其他学员的选课，均不统计
        createEnrollment(new LmsEnrollmentDO().setCourseId(4L)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()).setEffectiveDuration(30));
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setEffectiveDuration(20));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()).setEffectiveDuration(70));

        // 调用
        LmsEnrollmentUserSummaryRespBO summary = enrollmentService.getEnrollmentUserSummary(STUDENT_ID);
        // 断言：只统计学员的有效选课
        assertEquals(3, summary.getTotalCourseCount());
        assertEquals(1, summary.getFinishedCourseCount());
        assertEquals(1, summary.getLearningCourseCount());
        assertEquals(150L, summary.getTotalEffectiveDuration());

        // 调用：没有选课的学员
        LmsEnrollmentUserSummaryRespBO emptySummary = enrollmentService.getEnrollmentUserSummary(1024L);
        // 断言：各项为 0
        assertEquals(0, emptySummary.getTotalCourseCount());
        assertEquals(0, emptySummary.getFinishedCourseCount());
        assertEquals(0, emptySummary.getLearningCourseCount());
        assertEquals(0L, emptySummary.getTotalEffectiveDuration());
    }

    @Test
    public void testGetTopEnrollmentCountGroupByCourseId() {
        // mock 数据：三门课程，选课人数分别为 1、2、1
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(2L));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L));

        // 调用
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getTopEnrollmentCountGroupByCourseId(2);
        // 断言：按选课人数倒序，人数相同时按课程编号升序，只返回前 2 条
        assertEquals(Arrays.asList(2L, 1L), convertList(stats, LmsEnrollmentGroupStatRespBO::getGroupId));
        assertEquals(2L, stats.get(0).getTotal());
        assertEquals(0L, stats.get(0).getFinishTotal());
    }

    @Test
    public void testGetEnrollmentCountGroupByDeptId() {
        // mock 数据：默认部门的三条选课，分别为未开始、已完成、已退课
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        // mock 数据：另一部门的一条已完成选课
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setDeptId(OTHER_DEPT_ID).setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getEnrollmentCountGroupByDeptId();
        // 断言：按部门分组，不统计已退课
        assertEquals(2, stats.size());
        Map<Long, LmsEnrollmentGroupStatRespBO> statMap = convertMap(stats, LmsEnrollmentGroupStatRespBO::getGroupId);
        assertEquals(2L, statMap.get(DEPT_ID).getTotal());
        assertEquals(1L, statMap.get(DEPT_ID).getFinishTotal());
        assertEquals(1L, statMap.get(OTHER_DEPT_ID).getTotal());
        assertEquals(1L, statMap.get(OTHER_DEPT_ID).getFinishTotal());
    }

    @Test
    public void testGetEnrollmentFinishCountMapGroupByDate() {
        // mock 数据：开始时间之后完课、开始时间之前完课、未完课
        LocalDateTime finishTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .setFinishTime(finishTime));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .setFinishTime(finishTime.minusDays(5)));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L));

        // 调用
        Map<LocalDate, Long> countMap = enrollmentService.getEnrollmentFinishCountMapGroupByDate(finishTime.minusDays(1));
        // 断言：按完课日期统计，开始时间之前的不统计
        assertEquals(Collections.singletonMap(finishTime.toLocalDate(), 1L), countMap);
    }

    @Test
    public void testGetEnrollmentCreateCountMapGroupByDate() {
        // mock 数据：同一天的两条选课，以及开始时间之前的一条选课
        LocalDateTime createTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L), createTime);
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L), createTime.plusHours(1));
        createEnrollment(new LmsEnrollmentDO().setCourseId(3L), createTime.minusDays(5));

        // 调用
        Map<LocalDate, Long> countMap = enrollmentService.getEnrollmentCreateCountMapGroupByDate(createTime.minusDays(1));
        // 断言：按选课日期统计，开始时间之前的不统计
        assertEquals(Collections.singletonMap(createTime.toLocalDate(), 2L), countMap);
    }

    @Test
    public void testGetTopDurationUserList() {
        // mock 数据：学员 102 学习 300 秒；默认学员两门课共 150 秒、完成 1 门；学员 101 一门课 150 秒、未完成
        createEnrollment(new LmsEnrollmentDO().setUserId(102L).setCourseId(1L).setEffectiveDuration(300));
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setEffectiveDuration(100)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setEffectiveDuration(50));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L).setEffectiveDuration(150));
        // mock 数据：已退课、学员视角试学、学习时长为 0 的学员不参与排行
        createEnrollment(new LmsEnrollmentDO().setUserId(103L).setCourseId(1L).setEffectiveDuration(1000)
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(104L).setCourseId(1L).setEffectiveDuration(1000)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW));
        createEnrollment(new LmsEnrollmentDO().setUserId(105L).setCourseId(1L).setEffectiveDuration(0));

        // 调用
        List<LmsEnrollmentUserRankRespBO> ranks = enrollmentService.getTopDurationUserList(10);
        // 断言：按学习时长倒序，时长相同时完成课程数多的在前
        assertEquals(Arrays.asList(102L, STUDENT_ID, OTHER_STUDENT_ID), convertList(ranks, LmsEnrollmentUserRankRespBO::getUserId));
        LmsEnrollmentUserRankRespBO rank = ranks.get(1);
        assertEquals(150L, rank.getEffectiveDuration());
        assertEquals(1L, rank.getFinishedCourseCount());
        assertEquals(2L, rank.getTotalCourseCount());

        // 调用：只返回前 2 名
        List<LmsEnrollmentUserRankRespBO> topRanks = enrollmentService.getTopDurationUserList(2);
        // 断言
        assertEquals(Arrays.asList(102L, STUDENT_ID), convertList(topRanks, LmsEnrollmentUserRankRespBO::getUserId));
    }

    @Test
    public void testGetActiveUnfinishedListByUserId() {
        // mock 数据：学习中、未开始、学习中（最近学习）的选课
        LmsEnrollmentDO learning = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO notStarted = createEnrollment(new LmsEnrollmentDO().setCourseId(2L));
        LmsEnrollmentDO latest = createEnrollment(new LmsEnrollmentDO().setCourseId(3L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LocalDateTime time = LocalDateTime.of(2026, 12, 20, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(learning.getId()).setLastStudyTime(time));
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(latest.getId()).setLastStudyTime(time.plusDays(1)));
        // mock 数据：已完成、已退课、学员视角试学、其他学员的选课不返回
        createEnrollment(new LmsEnrollmentDO().setCourseId(4L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(5L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(6L).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));

        // 调用
        List<LmsEnrollmentDO> list = enrollmentService.getActiveUnfinishedListByUserId(STUDENT_ID, 10);
        // 断言：按最近学习时间倒序，没有学习时间的排在最后
        assertEquals(Arrays.asList(latest.getId(), learning.getId(), notStarted.getId()), convertList(list, LmsEnrollmentDO::getId));

        // 调用：限制数量
        List<LmsEnrollmentDO> limitList = enrollmentService.getActiveUnfinishedListByUserId(STUDENT_ID, 1);
        // 断言
        assertEquals(Collections.singletonList(latest.getId()), convertList(limitList, LmsEnrollmentDO::getId));
    }

    @Test
    public void testAcknowledgeEnrollment_success() {
        // mock 数据：开启合规承诺的课程，已完成的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireAcknowledgement(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        enrollmentService.acknowledgeEnrollment(enrollment.getId(), STUDENT_ID);
        // 断言：记录确认时间
        assertNotNull(enrollmentMapper.selectById(enrollment.getId()).getAcknowledgeTime());
    }

    @Test
    public void testAcknowledgeEnrollment_idempotent() {
        // mock 数据：开启合规承诺的课程，已确认的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireAcknowledgement(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LocalDateTime acknowledgeTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId()).setAcknowledgeTime(acknowledgeTime));

        // 调用
        enrollmentService.acknowledgeEnrollment(enrollment.getId(), STUDENT_ID);
        // 断言：确认时间不变
        assertEquals(acknowledgeTime, enrollmentMapper.selectById(enrollment.getId()).getAcknowledgeTime());
    }

    @Test
    public void testAcknowledgeEnrollment_notFinished() {
        // mock 数据：开启合规承诺的课程，学习中的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireAcknowledgement(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.acknowledgeEnrollment(enrollment.getId(), STUDENT_ID),
                ENROLLMENT_ACKNOWLEDGE_NOT_ALLOWED);
        // 断言：未记录确认时间
        assertNull(enrollmentMapper.selectById(enrollment.getId()).getAcknowledgeTime());
    }

    @Test
    public void testAcknowledgeEnrollment_notEnabled() {
        // mock 数据：未开启合规承诺的课程，已完成的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireAcknowledgement(false));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.acknowledgeEnrollment(enrollment.getId(), STUDENT_ID),
                ENROLLMENT_ACKNOWLEDGE_NOT_ALLOWED);
    }

    @Test
    public void testSignOffEnrollment_success() {
        // mock 数据：只开启讲师签字核验的课程，已完成的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireSignOff(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        enrollmentService.signOffEnrollment(enrollment.getId(), 1L);
        // 断言：记录核验人与核验时间
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(1L, dbEnrollment.getSignOffUserId());
        assertNotNull(dbEnrollment.getSignOffTime());
    }

    @Test
    public void testSignOffEnrollment_idempotent() {
        // mock 数据：开启讲师签字核验的课程，已核验的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireSignOff(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LocalDateTime signOffTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(enrollment.getId()).setSignOffUserId(2L)
                .setSignOffTime(signOffTime));

        // 调用
        enrollmentService.signOffEnrollment(enrollment.getId(), 1L);
        // 断言：核验人与核验时间不变
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(2L, dbEnrollment.getSignOffUserId());
        assertEquals(signOffTime, dbEnrollment.getSignOffTime());
    }

    @Test
    public void testSignOffEnrollment_waitAcknowledge() {
        // mock 数据：同时开启合规承诺与讲师签字核验的课程，已完成但未确认承诺的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireAcknowledgement(true).setRequireSignOff(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.signOffEnrollment(enrollment.getId(), 1L),
                ENROLLMENT_SIGN_OFF_WAIT_ACKNOWLEDGE);
        // 断言：未记录核验
        assertNull(enrollmentMapper.selectById(enrollment.getId()).getSignOffTime());
    }

    @Test
    public void testSignOffEnrollment_notFinished() {
        // mock 数据：开启讲师签字核验的课程，学习中的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setRequireSignOff(true));
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> enrollmentService.signOffEnrollment(enrollment.getId(), 1L),
                ENROLLMENT_SIGN_OFF_NOT_ALLOWED);
    }

    @Test
    public void testGetEnrollmentFunnel_global() {
        LocalDateTime now = LocalDateTime.now();
        // mock 数据：从未学习且选课超过 7 天（静默）
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L), now.minusDays(10));
        // mock 数据：学习中、进度过半、近期学习、已逾期
        LmsEnrollmentDO overdue = createEnrollment(new LmsEnrollmentDO().setCourseId(2L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus())
                .setLastStudyTime(now.minusDays(1)).setDeadline(now.minusDays(1)));
        updateEnrollmentProgress(overdue.getId(), "60", 3);
        // mock 数据：学习中、8 天未学习（静默）、2 天后截止（临期），同时命中两种风险
        LmsEnrollmentDO multiRisk = createEnrollment(new LmsEnrollmentDO().setCourseId(3L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus())
                .setLastStudyTime(now.minusDays(8)).setDeadline(now.plusDays(2)));
        updateEnrollmentProgress(multiRisk.getId(), "20", 1);
        // mock 数据：已完成的选课，即使已逾期、长期未学习也不计入风险
        LmsEnrollmentDO finished = createEnrollment(new LmsEnrollmentDO().setCourseId(4L)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .setLastStudyTime(now.minusDays(30)).setDeadline(now.minusDays(5)));
        updateEnrollmentProgress(finished.getId(), "100", 5);
        // mock 数据：已退课、学员视角试学不统计
        createEnrollment(new LmsEnrollmentDO().setCourseId(5L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()),
                now.minusDays(10));
        createEnrollment(new LmsEnrollmentDO().setCourseId(6L).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW), now.minusDays(10));

        // 调用
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO());
        // 断言：转化漏斗
        assertEquals(4, funnel.getEnrolledCount());
        assertEquals(3, funnel.getStartedCount());
        assertEquals(2, funnel.getHalfFinishedCount());
        assertEquals(1, funnel.getFinishedCount());
        assertEquals(new BigDecimal("75.00"), funnel.getStartRate());
        assertEquals(new BigDecimal("50.00"), funnel.getHalfFinishRate());
        assertEquals(new BigDecimal("25.00"), funnel.getFinishRate());
        // 断言：风险人数，同时命中多种风险的选课只计 1 次风险总人数
        assertEquals(2, funnel.getSilentCount());
        assertEquals(1, funnel.getOverdueCount());
        assertEquals(1, funnel.getExpiringCount());
        assertEquals(3, funnel.getRiskCount());
        assertEquals(7, funnel.getSilentDays());
        // 断言：未指定课程与计划时，不返回分布
        assertTrue(funnel.getLessonDropoffs().isEmpty());
        assertTrue(funnel.getCourseDropoffs().isEmpty());

        // 调用：静默天数阈值调整为 30 天
        LmsEnrollmentFunnelRespBO silentFunnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setSilentDays(30));
        // 断言：不再有静默学员
        assertEquals(0, silentFunnel.getSilentCount());
        assertEquals(2, silentFunnel.getRiskCount());
        assertEquals(30, silentFunnel.getSilentDays());
    }

    @Test
    public void testGetEnrollmentFunnel_course() {
        // mock 数据：课程的 3 个课时
        LmsCourseDO course = createCourse(new LmsCourseDO());
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), 2);
        LmsCourseLessonDO lesson3 = createLesson(course.getId(), 3);
        // mock 数据：课程的 4 条有效选课，以及其他课程的选课
        LmsEnrollmentDO enrollment1 = createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO enrollment2 = createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO enrollment3 = createEnrollment(new LmsEnrollmentDO().setUserId(102L).setCourseId(course.getId())
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        LmsEnrollmentDO enrollment4 = createEnrollment(new LmsEnrollmentDO().setUserId(103L).setCourseId(course.getId()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(course.getId() + 100));
        // mock 方法：课时 1 有 3 人开始且全部完成，课时 2 有 2 人开始、1 人完成，课时 3 没有学习记录
        Map<Long, LmsLessonRecordStatRespBO> statMap = new HashMap<>();
        statMap.put(lesson1.getId(), new LmsLessonRecordStatRespBO().setLessonId(lesson1.getId()).setStartedCount(3).setFinishedCount(3));
        statMap.put(lesson2.getId(), new LmsLessonRecordStatRespBO().setLessonId(lesson2.getId()).setStartedCount(2).setFinishedCount(1));
        when(learnService.getLessonRecordStatMapByCourseIdAndEnrollmentIds(eq(course.getId()), eq(new HashSet<>(Arrays.asList(
                enrollment1.getId(), enrollment2.getId(), enrollment3.getId(), enrollment4.getId()))))).thenReturn(statMap);

        // 调用
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setCourseId(course.getId()));
        // 断言：只统计课程的选课
        assertEquals(4, funnel.getEnrolledCount());
        assertEquals(3, funnel.getStartedCount());
        assertEquals(1, funnel.getFinishedCount());
        // 断言：逐课时流失，按章节与课时顺序；第 1 课时以有效选课总数为基准
        List<LmsEnrollmentFunnelRespBO.LessonDropoff> dropoffs = funnel.getLessonDropoffs();
        assertEquals(3, dropoffs.size());
        assertLessonDropoff(dropoffs.get(0), lesson1, 3, 3, "75.00", 1);
        assertLessonDropoff(dropoffs.get(1), lesson2, 2, 1, "25.00", 2);
        assertLessonDropoff(dropoffs.get(2), lesson3, 0, 0, "0.00", 1);
        // 断言：指定课程时，不返回计划内逐课程分布
        assertTrue(funnel.getCourseDropoffs().isEmpty());
    }

    @Test
    public void testGetEnrollmentFunnel_plan() {
        // mock 数据：计划内课程 1 有 2 条选课（1 条已完成），课程 2 有 1 条未开始的选课，课程 3 没有选课
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L).setPlanId(PLAN_ID)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setCourseId(2L).setPlanId(PLAN_ID));
        // mock 数据：其他计划、自主选课不统计
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setPlanId(PLAN_ID + 1));
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L));
        // mock 方法：计划课程按学习顺序排列
        when(planService.getPlanCourseListByPlanIds(eq(Collections.singleton(PLAN_ID)))).thenReturn(Arrays.asList(
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(1L).setRequired(true).setSort(1),
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(2L).setRequired(false).setSort(2),
                new LmsPlanCourseDO().setPlanId(PLAN_ID).setCourseId(3L).setRequired(true).setSort(3)));

        // 调用
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setPlanId(PLAN_ID));
        // 断言：只统计计划的选课
        assertEquals(3, funnel.getEnrolledCount());
        assertEquals(2, funnel.getStartedCount());
        assertEquals(1, funnel.getFinishedCount());
        // 断言：计划内逐课程完课分布，按计划课程顺序
        List<LmsEnrollmentFunnelRespBO.CourseDropoff> dropoffs = funnel.getCourseDropoffs();
        assertEquals(Arrays.asList(1L, 2L, 3L), convertList(dropoffs, LmsEnrollmentFunnelRespBO.CourseDropoff::getCourseId));
        assertCourseDropoff(dropoffs.get(0), true, 2, 2, 1, new BigDecimal("50.00"));
        assertCourseDropoff(dropoffs.get(1), false, 1, 0, 0, new BigDecimal("0.00"));
        assertCourseDropoff(dropoffs.get(2), true, 0, 0, 0, BigDecimal.ZERO);
        // 断言：未指定课程时，不返回逐课时流失分布
        assertTrue(funnel.getLessonDropoffs().isEmpty());

        // 调用：不存在的计划
        LmsEnrollmentFunnelRespBO emptyFunnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setPlanId(999L));
        // 断言：返回空分布
        assertEquals(0, emptyFunnel.getEnrolledCount());
        assertTrue(emptyFunnel.getCourseDropoffs().isEmpty());
    }

    @Test
    public void testGetEnrollmentFunnel_dept() {
        // mock 数据：本部门、子部门、其他部门的选课
        createEnrollment(new LmsEnrollmentDO().setCourseId(1L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setDeptId(12L).setCourseId(1L));
        createEnrollment(new LmsEnrollmentDO().setUserId(102L).setDeptId(OTHER_DEPT_ID).setCourseId(1L));
        // mock 方法：子部门
        when(deptApi.getChildDeptList(eq(DEPT_ID))).thenReturn(Collections.singletonList(new DeptRespDTO().setId(12L)));

        // 调用
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setDeptId(DEPT_ID));
        // 断言：包含子部门，不含其他部门
        assertEquals(2, funnel.getEnrolledCount());
        assertEquals(1, funnel.getFinishedCount());
        assertEquals(new BigDecimal("50.00"), funnel.getFinishRate());
    }

    @Test
    public void testGetEnrollmentFunnel_empty() {
        // mock 数据：没有课时的课程，且没有选课
        LmsCourseDO course = createCourse(new LmsCourseDO());

        // 调用
        LmsEnrollmentFunnelRespBO funnel = enrollmentService.getEnrollmentFunnel(new LmsEnrollmentFunnelReqVO().setCourseId(course.getId()));
        // 断言：各项为 0，转化率为 0
        assertEquals(0, funnel.getEnrolledCount());
        assertEquals(0, funnel.getStartedCount());
        assertEquals(0, funnel.getHalfFinishedCount());
        assertEquals(0, funnel.getFinishedCount());
        assertEquals(BigDecimal.ZERO, funnel.getStartRate());
        assertEquals(BigDecimal.ZERO, funnel.getHalfFinishRate());
        assertEquals(BigDecimal.ZERO, funnel.getFinishRate());
        assertEquals(0, funnel.getRiskCount());
        assertTrue(funnel.getLessonDropoffs().isEmpty());
        assertTrue(funnel.getCourseDropoffs().isEmpty());
    }

    @Test
    public void testGetEnrollmentRiskPage_success() {
        LocalDateTime now = LocalDateTime.now();
        LmsEnrollmentDO silent = createRiskEnrollments(now);

        // 调用
        PageResult<LmsEnrollmentRiskRespBO> pageResult = enrollmentService.getEnrollmentRiskPage(new LmsEnrollmentRiskPageReqVO());
        // 断言：只返回命中风险的未完成选课；从未学习的在前，其余按最近学习时间升序
        assertEquals(3, pageResult.getTotal());
        assertEquals(3, pageResult.getList().size());
        LmsEnrollmentRiskRespBO silentRisk = pageResult.getList().get(0);
        assertEquals(silent.getId(), silentRisk.getEnrollment().getId());
        assertEquals(Collections.singletonList(LmsEnrollmentRiskTypeEnum.SILENT.getType()), silentRisk.getRiskTypes());
        assertEquals(10, silentRisk.getInactiveDays());
        LmsEnrollmentRiskRespBO multiRisk = pageResult.getList().get(1);
        assertEquals(3L, multiRisk.getEnrollment().getCourseId());
        assertEquals(Arrays.asList(LmsEnrollmentRiskTypeEnum.EXPIRING.getType(), LmsEnrollmentRiskTypeEnum.SILENT.getType()),
                multiRisk.getRiskTypes());
        assertEquals(8, multiRisk.getInactiveDays());
        LmsEnrollmentRiskRespBO overdueRisk = pageResult.getList().get(2);
        assertEquals(2L, overdueRisk.getEnrollment().getCourseId());
        assertEquals(Collections.singletonList(LmsEnrollmentRiskTypeEnum.OVERDUE.getType()), overdueRisk.getRiskTypes());
        assertEquals(1, overdueRisk.getInactiveDays());
    }

    @Test
    public void testGetEnrollmentRiskPage_riskType() {
        LocalDateTime now = LocalDateTime.now();
        LmsEnrollmentDO silent = createRiskEnrollments(now);

        // 调用：静默未学
        PageResult<LmsEnrollmentRiskRespBO> silentResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setRiskType(LmsEnrollmentRiskTypeEnum.SILENT.getType()));
        // 断言
        assertEquals(2, silentResult.getTotal());
        assertEquals(Arrays.asList(silent.getCourseId(), 3L), convertList(silentResult.getList(), risk -> risk.getEnrollment().getCourseId()));

        // 调用：已逾期
        PageResult<LmsEnrollmentRiskRespBO> overdueResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setRiskType(LmsEnrollmentRiskTypeEnum.OVERDUE.getType()));
        // 断言
        assertEquals(1, overdueResult.getTotal());
        assertEquals(Collections.singletonList(2L), convertList(overdueResult.getList(), risk -> risk.getEnrollment().getCourseId()));

        // 调用：临期预警
        PageResult<LmsEnrollmentRiskRespBO> expiringResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setRiskType(LmsEnrollmentRiskTypeEnum.EXPIRING.getType()));
        // 断言
        assertEquals(1, expiringResult.getTotal());
        assertEquals(Collections.singletonList(3L), convertList(expiringResult.getList(), risk -> risk.getEnrollment().getCourseId()));

        // 调用：静默未学，静默天数阈值调整为 30 天
        PageResult<LmsEnrollmentRiskRespBO> longSilentResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setRiskType(LmsEnrollmentRiskTypeEnum.SILENT.getType()).setSilentDays(30));
        // 断言：没有静默学员
        assertEquals(0, longSilentResult.getTotal());
        assertTrue(longSilentResult.getList().isEmpty());
    }

    @Test
    public void testGetEnrollmentRiskPage_nickname() {
        LocalDateTime now = LocalDateTime.now();
        // mock 数据：学员与另一学员都是静默选课
        LmsEnrollmentDO enrollment = createEnrollment(new LmsEnrollmentDO().setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()).setLastStudyTime(now.minusDays(10)));
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(1L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus()).setLastStudyTime(now.minusDays(10)));
        // mock 方法：按昵称匹配学员
        when(adminUserApi.getUserListByNickname(eq("张"))).thenReturn(Collections.singletonList(
                buildUser(STUDENT_ID, "张三", DEPT_ID, CommonStatusEnum.ENABLE.getStatus())));

        // 调用
        PageResult<LmsEnrollmentRiskRespBO> pageResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setNickname("张"));
        // 断言：只返回匹配学员的选课
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(enrollment.getId(), pageResult.getList().get(0).getEnrollment().getId());

        // 调用：昵称没有匹配的学员
        PageResult<LmsEnrollmentRiskRespBO> emptyResult = enrollmentService.getEnrollmentRiskPage(
                new LmsEnrollmentRiskPageReqVO().setNickname("无"));
        // 断言：返回空分页
        assertEquals(0, emptyResult.getTotal());
        assertTrue(emptyResult.getList().isEmpty());
    }

    /**
     * 创建风险分页的选课：静默、已逾期、静默且临期的风险选课各 1 条，以及不命中风险或不统计的选课
     *
     * @param now 当前时间
     * @return 静默的选课
     */
    private LmsEnrollmentDO createRiskEnrollments(LocalDateTime now) {
        // 静默：从未学习，选课 10 天
        LmsEnrollmentDO silent = new LmsEnrollmentDO().setCourseId(1L);
        createEnrollment(silent, now.minusDays(10));
        // 已逾期：1 天前学习，1 天前截止
        createEnrollment(new LmsEnrollmentDO().setUserId(OTHER_STUDENT_ID).setCourseId(2L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus())
                .setLastStudyTime(now.minusDays(1)).setDeadline(now.minusDays(1)));
        // 静默且临期：8 天前学习，2 天后截止
        createEnrollment(new LmsEnrollmentDO().setUserId(102L).setCourseId(3L)
                .setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus())
                .setLastStudyTime(now.minusDays(8)).setDeadline(now.plusDays(2)));
        // 不命中风险：近期学习、没有截止时间
        createEnrollment(new LmsEnrollmentDO().setCourseId(4L).setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus())
                .setLastStudyTime(now.minusDays(1)));
        // 不统计：已完成、已退课、学员视角试学
        createEnrollment(new LmsEnrollmentDO().setCourseId(5L).setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .setLastStudyTime(now.minusDays(30)).setDeadline(now.minusDays(5)));
        createEnrollment(new LmsEnrollmentDO().setCourseId(6L).setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()),
                now.minusDays(10));
        createEnrollment(new LmsEnrollmentDO().setCourseId(7L).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW), now.minusDays(10));
        return silent;
    }

    private static void assertLessonDropoff(LmsEnrollmentFunnelRespBO.LessonDropoff dropoff, LmsCourseLessonDO lesson,
                                            int startedCount, int finishedCount, String finishRate, int dropoffCount) {
        assertEquals(lesson.getId(), dropoff.getLessonId());
        assertEquals(lesson.getName(), dropoff.getLessonName());
        assertEquals(lesson.getChapterId(), dropoff.getChapterId());
        assertEquals(startedCount, dropoff.getStartedCount());
        assertEquals(finishedCount, dropoff.getFinishedCount());
        assertEquals(new BigDecimal(finishRate), dropoff.getFinishRate());
        assertEquals(dropoffCount, dropoff.getDropoffCount());
    }

    private static void assertCourseDropoff(LmsEnrollmentFunnelRespBO.CourseDropoff dropoff, Boolean required,
                                            int enrolledCount, int startedCount, int finishedCount, BigDecimal finishRate) {
        assertEquals(required, dropoff.getRequired());
        assertEquals(enrolledCount, dropoff.getEnrolledCount());
        assertEquals(startedCount, dropoff.getStartedCount());
        assertEquals(finishedCount, dropoff.getFinishedCount());
        assertEquals(finishRate, dropoff.getFinishRate());
    }

    private static AdminUserRespDTO buildUser(Long id, String nickname, Long deptId, Integer status) {
        return new AdminUserRespDTO().setId(id).setNickname(nickname).setDeptId(deptId).setStatus(status);
    }

    /**
     * 模拟选课的学习进度与已完成课时数
     */
    private void updateEnrollmentProgress(Long id, String progress, Integer finishedLessonCount) {
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(id).setProgress(new BigDecimal(progress))
                .setFinishedLessonCount(finishedLessonCount));
    }

    private void mockUserDept() {
        AdminUserRespDTO user = new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID);
        when(adminUserApi.getUser(eq(STUDENT_ID))).thenReturn(user);
    }

    /**
     * 模拟选课已学习：设置进度、完成课时数、有效时长、最近学习课时与学习时间
     */
    private void updateEnrollmentLearned(Long id) {
        LocalDateTime time = LocalDateTime.of(2026, 12, 20, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(id).setProgress(new BigDecimal("100"))
                .setFinishedLessonCount(1).setEffectiveDuration(60).setLastLessonId(1L)
                .setStartTime(time).setLastStudyTime(time).setFinishTime(time));
    }

    private void assertEnrollmentStatus(LmsEnrollmentStatusEnum expected, Long id) {
        assertEquals(expected.getStatus(), enrollmentMapper.selectById(id).getStatus());
    }

    /**
     * 创建课程；没有设置名称、状态时，使用默认名称、已发布
     */
    private LmsCourseDO createCourse(LmsCourseDO course) {
        if (course.getName() == null) {
            course.setName("安全生产");
        }
        if (course.getStatus() == null) {
            course.setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        }
        course.setCategoryIds(Collections.singletonList(1L));
        courseMapper.insert(course);
        return course;
    }

    private LmsCourseLessonDO createLesson(Long courseId, Integer sort) {
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId()).setName("课时" + sort)
                .setType(LmsLessonTypeEnum.ARTICLE.getType()).setContent("课时内容").setDuration(0).setSort(sort);
        lessonMapper.insert(lesson);
        return lesson;
    }

    private void createEnrollment(LmsEnrollmentDO enrollment, LocalDateTime createTime) {
        enrollment.setCreateTime(createTime);
        createEnrollment(enrollment);
    }

    /**
     * 创建选课；没有设置学员、部门、计划、状态时，使用默认学员、默认部门、自主选课、未开始
     */
    private LmsEnrollmentDO createEnrollment(LmsEnrollmentDO enrollment) {
        if (enrollment.getUserId() == null) {
            enrollment.setUserId(STUDENT_ID);
        }
        if (enrollment.getDeptId() == null) {
            enrollment.setDeptId(DEPT_ID);
        }
        if (enrollment.getPlanId() == null) {
            enrollment.setPlanId(LmsEnrollmentDO.PLAN_ID_NONE);
        }
        if (enrollment.getStatus() == null) {
            enrollment.setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());
        }
        enrollment.setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

}
