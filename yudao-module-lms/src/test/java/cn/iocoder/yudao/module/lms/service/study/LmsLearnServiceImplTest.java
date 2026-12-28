package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsCreditRecordMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsLessonRecordMapper;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateSourceTypeEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateServiceImpl;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsLearnServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsLearnServiceImpl.class, LmsEnrollmentServiceImpl.class, LmsCreditRecordServiceImpl.class,
        LmsCourseServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class,
        LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class, LmsCertificateServiceImpl.class})
public class LmsLearnServiceImplTest extends BaseDbUnitTest {

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long DEPT_ID = 10L;

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @Resource
    private LmsLessonRecordMapper lessonRecordMapper;
    @Resource
    private LmsCreditRecordMapper creditRecordMapper;
    @Resource
    private LmsCertificateMapper certificateMapper;
    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;
    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsPlanUserMapper planUserMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsPlanAttendanceService planAttendanceService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @Test
    public void testValidateEnrollmentAccess_notOwner() {
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), 0L);

        // 他人的选课按不存在处理，避免探测
        assertServiceException(() -> learnService.validateEnrollmentAccess(OTHER_STUDENT_ID, enrollment.getId()),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testValidateEnrollmentAccess_withdrawn() {
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), 0L);
        enrollmentMapper.updateWithdrawById(enrollment.getId(), LocalDateTime.now());

        assertServiceException(() -> learnService.validateEnrollmentAccess(STUDENT_ID, enrollment.getId()),
                ENROLLMENT_WITHDRAWN);
    }

    @Test
    public void testValidateEnrollmentAccess_courseLocked() {
        LmsCourseDO first = createCourse();
        LmsCourseDO second = createCourse();
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setEnforceCourseOrder(true));
        createPlanCourse(plan.getId(), first.getId(), true, 0);
        createPlanCourse(plan.getId(), second.getId(), true, 1);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsEnrollmentDO firstEnrollment = createEnrollment(STUDENT_ID, first.getId(), plan.getId());
        LmsEnrollmentDO secondEnrollment = createEnrollment(STUDENT_ID, second.getId(), plan.getId());

        // 前一门必修课程完成后，才能学习下一门
        assertServiceException(() -> learnService.validateEnrollmentAccess(STUDENT_ID, secondEnrollment.getId()),
                LESSON_RECORD_COURSE_LOCKED);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(firstEnrollment.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        assertNotNull(learnService.validateEnrollmentAccess(STUDENT_ID, secondEnrollment.getId()));
    }

    @Test
    public void testValidateLessonAccess_sequentialLocked() {
        LmsCourseDO course = createCourse(new LmsCourseDO().setSequential(true));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        assertServiceException(() -> learnService.completeLesson(STUDENT_ID, enrollment.getId(), second.getId()),
                LESSON_RECORD_LOCKED);
        learnService.completeLesson(STUDENT_ID, enrollment.getId(), first.getId());
        learnService.completeLesson(STUDENT_ID, enrollment.getId(), second.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
    }

    @Test
    public void testHeartbeat_success() {
        // mock 数据：200 秒的视频，不允许拖动与倍速
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        // 调用：首次上报
        LmsPortalHeartbeatRespVO respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 15, 15));
        // 断言
        assertFalse(respVO.getFinished());
        assertEquals(15, respVO.getMaxWatchedPosition());
        assertProgress("7.5", respVO.getProgress());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), respVO.getEnrollmentStatus());

        // 调用：15 秒后继续上报
        updateLastHeartbeatTime(15);
        respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 30, 15));
        // 断言：最远位置、有效时长与续播位置都向前推进
        assertProgress("15", respVO.getProgress());
        assertRecord(enrollment, lesson, 30, 30, 30);
        // 断言：更新选课的最近学习信息
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbEnrollment.getStatus());
        assertEquals(lesson.getId(), dbEnrollment.getLastLessonId());
        assertNotNull(dbEnrollment.getStartTime());
        assertNotNull(dbEnrollment.getLastStudyTime());
    }

    @Test
    public void testHeartbeat_tooFrequent() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);
        learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 15, 15));
        updateLastHeartbeatTime(0);

        // 调用：刚上报过，又立即上报
        LmsPortalHeartbeatRespVO respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 60, 45));
        // 断言：按真实经过的时间封顶，有效时长与最远位置都不推进
        assertEquals(15, respVO.getMaxWatchedPosition());
        assertRecord(enrollment, lesson, 15, 15, 15);
    }

    @Test
    public void testHeartbeat_repeatBeginning() {
        for (Boolean allowDrag : Arrays.asList(true, false)) {
            // mock 数据
            LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(allowDrag).setAllowSpeed(false));
            LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
            LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

            // 调用：重复观看前 10 秒
            for (int i = 0; i < 5; i++) {
                updateLastHeartbeatTime(10);
                learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 10, 10));
            }
            // 断言：有效时长累加，但学习进度停留在最远位置
            assertRecord(enrollment, lesson, 50, 10, 10);
            assertProgress("5", getLessonRecord(enrollment, lesson).getProgress());
        }
    }

    @Test
    public void testHeartbeat_dragDenied() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        // 调用：观看 10 秒后，拖到 130 秒
        LmsPortalHeartbeatRespVO respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 130, 10));
        // 断言：位置截断到观看秒数加 5 秒容差，续播位置也不前进到 130 秒
        assertEquals(15, respVO.getMaxWatchedPosition());
        assertProgress("7.5", respVO.getProgress());
        assertRecord(enrollment, lesson, 10, 15, 15);
    }

    @Test
    public void testHeartbeat_dragToEnd() {
        // mock 数据：允许拖动与倍速
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(true));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        // 调用：首次直接拖到片尾，并上报全部时长
        LmsPortalHeartbeatRespVO respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 200, 200));
        // 断言：最远位置到达片尾，但有效时长只按 30 秒、2 倍速累加，不会完课
        assertFalse(respVO.getFinished());
        assertProgress("30", respVO.getProgress());
        assertRecord(enrollment, lesson, 60, 200, 200);

        // 调用：离开很久后再次上报
        updateLastHeartbeatTime(3600);
        respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 200, 200));
        // 断言：单次时间增量最大为 60 秒，累加 120 秒后达到完课条件
        assertTrue(respVO.getFinished());
        assertProgress("90", respVO.getProgress());
    }

    @Test
    public void testHeartbeat_multipleLessons() {
        // mock 数据：同一学员的两个视频课时
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(false));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);
        learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, first, 30, 30));

        // 调用，并断言：切换到另一个课时，按该课时自身的首次心跳计算
        learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, second, 20, 20));
        assertRecord(enrollment, first, 30, 30, 30);
        assertRecord(enrollment, second, 20, 20, 20);

        // 调用，并断言：15 秒后继续学习，只累加 15 秒，不影响另一个课时
        updateLastHeartbeatTime(15);
        learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, second, 50, 30));
        assertRecord(enrollment, first, 30, 30, 30);
        assertRecord(enrollment, second, 35, 50, 50);
        assertProgress("17.5", getLessonRecord(enrollment, second).getProgress());
    }

    @Test
    public void testHeartbeat_finishAndSettle() {
        // mock 数据：100 秒的视频，配置学分与证书
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(true).setCredit(new BigDecimal("2.5"))
                .setCertificateTemplateId(createCertificateTemplate().getId()).setCertificateValidDays(365));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 100, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        // 调用，并断言：进度 89% 时未完课
        learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 60, 60));
        updateLastHeartbeatTime(30);
        LmsPortalHeartbeatRespVO respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 89, 29));
        assertProgress("89", respVO.getProgress());
        assertFalse(respVO.getFinished());
        assertEquals(0, creditRecordMapper.selectCount());

        // 调用：进度达到 90%
        updateLastHeartbeatTime(5);
        respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 90, 1));
        // 断言：课时、选课完成，学分入账并发证
        assertProgress("90", respVO.getProgress());
        assertTrue(respVO.getFinished());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), respVO.getEnrollmentStatus());
        assertNotNull(getLessonRecord(enrollment, lesson).getFinishTime());
        assertNotNull(enrollmentMapper.selectById(enrollment.getId()).getFinishTime());
        assertEquals(1, creditRecordMapper.selectCount());
        assertProgress("2.5", creditRecordMapper.selectList().get(0).getCredit());
        assertNotNull(certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.COURSE.getType(), enrollment.getId()));

        // 调用，并断言：完课后重新观看，只更新续播位置，不重复入账与发证
        updateLastHeartbeatTime(5);
        respVO = learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, lesson, 5, 5));
        assertTrue(respVO.getFinished());
        assertRecord(enrollment, lesson, 95, 90, 5);
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(1, certificateMapper.selectCount());
    }

    @Test
    public void testHeartbeat_invalid() {
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO video = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        LmsCourseLessonDO article = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        assertServiceException(() -> learnService.heartbeat(STUDENT_ID, buildHeartbeat(enrollment, article, 10, 10)),
                LESSON_RECORD_TYPE_NOT_MEDIA);
        assertServiceException(() -> learnService.heartbeat(OTHER_STUDENT_ID, buildHeartbeat(enrollment, video, 10, 10)),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testCompleteLesson_settlePlan() {
        // mock 数据：只有一门必修课程的培训计划，计划绑定证书
        LmsCourseDO course = createCourse(new LmsCourseDO().setCredit(new BigDecimal("2")));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus())
                .setCertificateTemplateId(createCertificateTemplate().getId()));
        createPlanCourse(plan.getId(), course.getId(), true, 0);
        LmsPlanUserDO planUser = createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), plan.getId());

        // 调用
        learnService.completeLesson(STUDENT_ID, enrollment.getId(), lesson.getId());
        // 断言：同步完成学分入账、计划结业与计划发证
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), getPlanUserStatus(plan.getId(), STUDENT_ID));
        assertNotNull(certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.PLAN.getType(), planUser.getId()));

        // 调用，并断言：重复完成时，不重复入账与发证
        learnService.completeLesson(STUDENT_ID, enrollment.getId(), lesson.getId());
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(1, certificateMapper.selectCount());
    }

    @Test
    public void testCompleteLesson_mediaDenied() {
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO video = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        LmsCourseLessonDO homework = createLesson(course.getId(), LmsLessonTypeEnum.HOMEWORK, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);

        // 音视频、作业不能直接申请完课
        assertServiceException(() -> learnService.completeLesson(STUDENT_ID, enrollment.getId(), video.getId()),
                LESSON_RECORD_TYPE_CANNOT_COMPLETE);
        assertServiceException(() -> learnService.completeLesson(STUDENT_ID, enrollment.getId(), homework.getId()),
                LESSON_RECORD_TYPE_CANNOT_COMPLETE);
    }

    @Test
    public void testDeleteLesson_refreshEnrollment() {
        // mock 数据：两个课时，一名学员学完第一个课时，另一名学员尚未开始
        LmsCourseDO course = createCourse(new LmsCourseDO().setCredit(new BigDecimal("2")));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);
        LmsEnrollmentDO otherEnrollment = createEnrollment(OTHER_STUDENT_ID, course.getId(), 0L);
        learnService.completeLesson(STUDENT_ID, enrollment.getId(), first.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());

        // 调用：删除没有学习记录的课时
        courseLessonService.deleteLesson(second.getId());
        // 断言：已学完其余课时的选课变为已完成，并入账学分
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbEnrollment.getStatus());
        assertProgress("100", dbEnrollment.getProgress());
        assertNotNull(dbEnrollment.getFinishTime());
        assertEquals(1, creditRecordMapper.selectCount());
        // 断言：未开始的选课不受影响
        assertEquals(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(),
                enrollmentMapper.selectById(otherEnrollment.getId()).getStatus());
    }

    @Test
    public void testGetTopEnrollmentCountGroupByCourseId() {
        // mock 数据：三门课程，选课人数分别为 1、2、1
        createEnrollment(STUDENT_ID, 1L, 0L);
        createEnrollment(STUDENT_ID, 2L, 0L);
        createEnrollment(OTHER_STUDENT_ID, 2L, 0L);
        createEnrollment(STUDENT_ID, 3L, 0L);

        // 调用
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getTopEnrollmentCountGroupByCourseId(2);
        // 断言：按选课人数倒序，人数相同时按课程编号升序，只返回前 2 条
        assertEquals(Arrays.asList(2L, 1L), convertList(stats, LmsEnrollmentGroupStatRespBO::getGroupId));
        assertEquals(2L, stats.get(0).getTotal());
        assertEquals(0L, stats.get(0).getFinishTotal());
    }

    @Test
    public void testGetEnrollmentCountGroupByDeptId() {
        // mock 数据：同一部门的三条选课，分别为未开始、已完成、已退课
        createEnrollment(STUDENT_ID, 1L, 0L);
        LmsEnrollmentDO finished = createEnrollment(STUDENT_ID, 2L, 0L);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(finished.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));
        LmsEnrollmentDO withdrawn = createEnrollment(STUDENT_ID, 3L, 0L);
        enrollmentMapper.updateWithdrawById(withdrawn.getId(), LocalDateTime.now());

        // 调用
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getEnrollmentCountGroupByDeptId();
        // 断言：不统计已退课
        assertEquals(1, stats.size());
        assertEquals(DEPT_ID, stats.get(0).getGroupId());
        assertEquals(2L, stats.get(0).getTotal());
        assertEquals(1L, stats.get(0).getFinishTotal());
    }

    @Test
    public void testGetEnrollmentCountMapGroupByDate() {
        // mock 数据：两条选课，其中一条在固定日期完课
        createEnrollment(STUDENT_ID, 1L, 0L);
        LmsEnrollmentDO finished = createEnrollment(STUDENT_ID, 2L, 0L);
        LocalDateTime finishTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(finished.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(finishTime));

        // 调用，并断言：按完课日期统计，开始时间之前的不统计
        assertEquals(Collections.singletonMap(finishTime.toLocalDate(), 1L),
                enrollmentService.getEnrollmentFinishCountMapGroupByDate(finishTime.minusDays(1)));
        assertTrue(enrollmentService.getEnrollmentFinishCountMapGroupByDate(finishTime.plusDays(1)).isEmpty());

        // 调用，并断言：按选课日期统计
        Map<LocalDate, Long> createCountMap = enrollmentService.getEnrollmentCreateCountMapGroupByDate(
                LocalDateTime.now().minusDays(1));
        assertEquals(2L, createCountMap.values().stream().mapToLong(Long::longValue).sum());
        assertTrue(createCountMap.containsKey(enrollmentMapper.selectById(finished.getId()).getCreateTime().toLocalDate()));
    }

    private LmsCourseDO createCourse() {
        return createCourse(new LmsCourseDO());
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
        return course;
    }

    private LmsCourseLessonDO createLesson(Long courseId, LmsLessonTypeEnum type, Integer duration, Integer sort) {
        // 每个课时使用独立的章节，按章节顺序排列
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId()).setName("课时" + sort)
                .setType(type.getType()).setContent("课时内容").setDuration(duration).setSort(sort);
        lessonMapper.insert(lesson);
        return lesson;
    }

    private LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(DEPT_ID).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        planMapper.insert(plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode()));
        return plan;
    }

    private void createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        planCourseMapper.insert(new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort));
    }

    private LmsPlanUserDO createPlanUser(Long planId, Long userId, LmsPlanUserStatusEnum status) {
        LmsPlanUserDO planUser = new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now());
        planUserMapper.insert(planUser);
        return planUser;
    }

    private LmsCertificateTemplateDO createCertificateTemplate() {
        LmsCertificateTemplateDO template = new LmsCertificateTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certificateTemplateMapper.insert(template);
        return template;
    }

    private Integer getPlanUserStatus(Long planId, Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        return planUser == null ? null : planUser.getStatus();
    }

    /**
     * 修改全部课时的有效心跳时间，模拟距离上次心跳经过的秒数
     */
    private void updateLastHeartbeatTime(int secondsAgo) {
        LocalDateTime lastHeartbeatTime = LocalDateTime.now().minusSeconds(secondsAgo);
        for (LmsLessonRecordDO record : lessonRecordMapper.selectList()) {
            if (record.getLastHeartbeatTime() != null) {
                lessonRecordMapper.updateById(new LmsLessonRecordDO().setId(record.getId()).setLastHeartbeatTime(lastHeartbeatTime));
            }
        }
    }

    private LmsLessonRecordDO getLessonRecord(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson) {
        return lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId());
    }

    private void assertRecord(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson, Integer effectiveDuration,
                              Integer maxWatchedPosition, Integer lastPosition) {
        LmsLessonRecordDO record = getLessonRecord(enrollment, lesson);
        assertEquals(effectiveDuration, record.getEffectiveDuration());
        assertEquals(maxWatchedPosition, record.getMaxWatchedPosition());
        assertEquals(lastPosition, record.getLastPosition());
    }

    private static void assertProgress(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static LmsPortalHeartbeatReqVO buildHeartbeat(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson,
                                                          int position, int watchedSeconds) {
        LmsPortalHeartbeatReqVO reqVO = new LmsPortalHeartbeatReqVO();
        reqVO.setEnrollmentId(enrollment.getId());
        reqVO.setLessonId(lesson.getId());
        reqVO.setPosition(position);
        reqVO.setWatchedSeconds(watchedSeconds);
        return reqVO;
    }

}
