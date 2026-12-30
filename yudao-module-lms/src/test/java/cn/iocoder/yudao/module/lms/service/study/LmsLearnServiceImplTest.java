package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordResetReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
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
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLearnRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonRecordStatRespBO;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.mzt.logapi.context.LogRecordContext;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsLearnServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsLearnServiceImpl.class, LmsEnrollmentServiceImpl.class, LmsCreditRecordServiceImpl.class,
        LmsCourseServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class,
        LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class, LmsCertificateServiceImpl.class})
public class LmsLearnServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 管理员用户编号
     */
    private static final Long ADMIN_ID = 1L;
    /**
     * 学员所在的部门编号
     */
    private static final Long DEPT_ID = 10L;

    @Resource
    private LmsLearnServiceImpl learnService;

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
    @MockitoBean
    private LmsHomeworkService homeworkService;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    @Test
    public void testValidateEnrollmentAccess_notOwner() {
        // mock 数据
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：他人的选课按不存在处理，避免探测
        assertServiceException(() -> learnService.validateEnrollmentAccess(enrollment.getId(), OTHER_STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testValidateEnrollmentAccess_withdrawn() {
        // mock 数据：已退课的选课
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        enrollmentMapper.updateWithdrawByIdAndUnfinished(enrollment.getId(), LocalDateTime.now());

        // 调用，并断言异常
        assertServiceException(() -> learnService.validateEnrollmentAccess(enrollment.getId(), STUDENT_ID),
                ENROLLMENT_WITHDRAWN);
    }

    @Test
    public void testValidateEnrollmentAccess_courseLocked() {
        // mock 数据：按顺序学习两门必修课程的培训计划
        LmsCourseDO first = createCourse();
        LmsCourseDO second = createCourse();
        LmsPlanDO plan = createPlan(new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setEnforceCourseOrder(true));
        createPlanCourse(plan.getId(), first.getId(), true, 0);
        createPlanCourse(plan.getId(), second.getId(), true, 1);
        createPlanUser(plan.getId(), STUDENT_ID, LmsPlanUserStatusEnum.TRAINING);
        LmsEnrollmentDO firstEnrollment = createEnrollment(STUDENT_ID, first.getId(), plan.getId());
        LmsEnrollmentDO secondEnrollment = createEnrollment(STUDENT_ID, second.getId(), plan.getId());

        // 调用，并断言异常：前一门必修课程未完成
        assertServiceException(() -> learnService.validateEnrollmentAccess(secondEnrollment.getId(), STUDENT_ID),
                LESSON_RECORD_COURSE_LOCKED);

        // mock 数据：完成前一门必修课程
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(firstEnrollment.getId())
                .setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()));

        // 调用
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(secondEnrollment.getId(), STUDENT_ID);
        // 断言：允许学习下一门
        assertEquals(secondEnrollment.getId(), enrollment.getId());
    }

    @Test
    public void testValidateEnrollmentAccess_preview() {
        // mock 数据：学员视角试学的选课，没有对应的培训计划
        LmsEnrollmentDO preview = createEnrollment(STUDENT_ID, createCourse().getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);

        // 调用
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(preview.getId(), STUDENT_ID);
        // 断言：不校验培训计划
        assertEquals(preview.getId(), enrollment.getId());
    }

    @Test
    public void testRecordAttachmentDownload_success() {
        // mock 数据：课程有两个附件，其中一个没有文件名
        LmsCourseDO course = createCourse(new LmsCourseDO().setAttachments(Arrays.asList(
                new LmsCourseDO.Attachment().setName("手册.pdf").setUrl("http://files.test/handbook.pdf"),
                new LmsCourseDO.Attachment().setUrl("http://files.test/guide.pdf"))));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用
        learnService.recordAttachmentDownload(enrollment.getId(), "http://files.test/handbook.pdf", STUDENT_ID);
        // 断言：记录课程与附件名称
        assertEquals(course.getId(), LogRecordContext.getVariable("courseId"));
        assertEquals("安全生产", LogRecordContext.getVariable("courseName"));
        assertEquals("手册.pdf", LogRecordContext.getVariable("fileName"));
        assertEquals(Boolean.TRUE, LogRecordContext.getVariable("recordLog"));

        // 调用：附件没有文件名
        learnService.recordAttachmentDownload(enrollment.getId(), "http://files.test/guide.pdf", STUDENT_ID);
        // 断言：取地址最后一段作为文件名
        assertEquals("guide.pdf", LogRecordContext.getVariable("fileName"));
    }

    @Test
    public void testRecordAttachmentDownload_preview() {
        // mock 数据：学员视角试学的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setAttachments(Collections.singletonList(
                new LmsCourseDO.Attachment().setName("手册.pdf").setUrl("http://files.test/handbook.pdf"))));
        LmsEnrollmentDO preview = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);

        // 调用
        learnService.recordAttachmentDownload(preview.getId(), "http://files.test/handbook.pdf", STUDENT_ID);
        // 断言：试学不记录日志
        assertEquals(Boolean.FALSE, LogRecordContext.getVariable("recordLog"));
    }

    @Test
    public void testRecordAttachmentDownload_attachmentNotExists() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setAttachments(Collections.singletonList(
                new LmsCourseDO.Attachment().setName("手册.pdf").setUrl("http://files.test/handbook.pdf"))));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：附件地址不属于该课程
        assertServiceException(() -> learnService.recordAttachmentDownload(enrollment.getId(),
                "http://files.test/other.pdf", STUDENT_ID), COURSE_ATTACHMENT_NOT_EXISTS);
        // 断言：没有记录日志上下文
        assertNull(LogRecordContext.getVariable("recordLog"));
    }

    @Test
    public void testRecordAttachmentDownload_notOwner() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setAttachments(Collections.singletonList(
                new LmsCourseDO.Attachment().setName("手册.pdf").setUrl("http://files.test/handbook.pdf"))));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：他人的选课按不存在处理
        assertServiceException(() -> learnService.recordAttachmentDownload(enrollment.getId(),
                "http://files.test/handbook.pdf", OTHER_STUDENT_ID), ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testRecordAttachmentDownload_withdrawn() {
        // mock 数据：已退课的选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setAttachments(Collections.singletonList(
                new LmsCourseDO.Attachment().setName("手册.pdf").setUrl("http://files.test/handbook.pdf"))));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        enrollmentMapper.updateWithdrawByIdAndUnfinished(enrollment.getId(), LocalDateTime.now());

        // 调用，并断言异常
        assertServiceException(() -> learnService.recordAttachmentDownload(enrollment.getId(),
                "http://files.test/handbook.pdf", STUDENT_ID), ENROLLMENT_WITHDRAWN);
    }

    @Test
    public void testCompleteLesson_preview() {
        // mock 数据：配置学分与证书的课程，学员视角试学
        LmsCourseDO course = createCourse(new LmsCourseDO().setCredit(new BigDecimal("2"))
                .setCertificateTemplateId(createCertificateTemplate().getId()).setCertificateValidDays(365));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO preview = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);

        // 调用
        learnService.completeLesson(preview.getId(), lesson.getId(), STUDENT_ID);
        // 断言：课时记录标记为试学，选课完成
        assertEquals(LmsEnrollmentDO.PLAN_ID_PREVIEW, getLessonRecord(preview, lesson).getPlanId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(preview.getId()).getStatus());
        // 断言：不入账学分，不颁发证书
        assertEquals(0, creditRecordMapper.selectCount());
        assertEquals(0, certificateMapper.selectCount());
    }

    @Test
    public void testGetLessonRecordCountAndEffectiveDuration_excludePreview() {
        // mock 数据：同一课时的正式学习记录与试学记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        LmsEnrollmentDO preview = createEnrollment(OTHER_STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);
        LmsLessonRecordDO record = learnService.getOrCreateLessonRecord(enrollment, lesson);
        LmsLessonRecordDO previewRecord = learnService.getOrCreateLessonRecord(preview, lesson);
        lessonRecordMapper.updateById(new LmsLessonRecordDO().setId(record.getId()).setEffectiveDuration(60));
        lessonRecordMapper.updateById(new LmsLessonRecordDO().setId(previewRecord.getId()).setEffectiveDuration(300));

        // 调用
        Long count = learnService.getLessonRecordCountByLessonId(lesson.getId());
        Long effectiveDuration = learnService.getEffectiveDurationSum(LocalDateTime.now().minusDays(1));
        // 断言：只统计正式学习记录
        assertEquals(LmsEnrollmentDO.PLAN_ID_NONE, record.getPlanId());
        assertEquals(LmsEnrollmentDO.PLAN_ID_PREVIEW, previewRecord.getPlanId());
        assertEquals(1L, count);
        assertEquals(60L, effectiveDuration);
    }

    @Test
    public void testDeletePreviewLessonRecordsByEnrollmentId() {
        // mock 数据：同一课时的正式学习记录与试学记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        LmsEnrollmentDO preview = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);
        learnService.getOrCreateLessonRecord(enrollment, lesson);
        LmsLessonRecordDO previewRecord = learnService.getOrCreateLessonRecord(preview, lesson);

        // 调用
        learnService.deletePreviewLessonRecordsByEnrollmentId(preview.getId());
        // 断言：删除试学记录及其试学作业，正式记录不受影响
        assertNull(getLessonRecord(preview, lesson));
        assertNotNull(getLessonRecord(enrollment, lesson));
        verify(homeworkService).deleteHomeworkListByLessonRecordIds(eq(Collections.singleton(previewRecord.getId())),
                eq(LmsEnrollmentDO.PLAN_ID_PREVIEW));

        // 调用：误传正式选课
        learnService.deletePreviewLessonRecordsByEnrollmentId(enrollment.getId());
        // 断言：正式记录不会被删除
        assertNotNull(getLessonRecord(enrollment, lesson));
    }

    @Test
    public void testResetLessonRecord() {
        // mock 数据：两个课时都已完成的自主选课
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO otherLesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.completeLesson(enrollment.getId(), lesson.getId(), STUDENT_ID);
        learnService.completeLesson(enrollment.getId(), otherLesson.getId(), STUDENT_ID);
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
        LmsLessonRecordDO otherRecord = getLessonRecord(enrollment, otherLesson);
        // 准备参数
        LmsLessonRecordResetReqVO reqVO = new LmsLessonRecordResetReqVO().setEnrollmentId(enrollment.getId())
                .setLessonId(otherLesson.getId());

        // 调用
        learnService.resetLessonRecord(reqVO);
        // 断言：删除该课时记录及其作业，其他课时记录不受影响
        assertNull(getLessonRecord(enrollment, otherLesson));
        assertNotNull(getLessonRecord(enrollment, lesson));
        verify(homeworkService).deleteHomeworkListByLessonRecordIds(eq(Collections.singleton(otherRecord.getId())),
                eq(LmsEnrollmentDO.PLAN_ID_NONE));
        // 断言：重算选课进度，回退为学习中
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbEnrollment.getStatus());
        assertProgress("50", dbEnrollment.getProgress());
        assertEquals(1, dbEnrollment.getFinishedLessonCount());
        assertNull(dbEnrollment.getFinishTime());

        // 调用：再次重置，课时记录已不存在
        learnService.resetLessonRecord(reqVO);
        // 断言：幂等返回，不再删除作业，选课进度不变
        verify(homeworkService).deleteHomeworkListByLessonRecordIds(eq(Collections.singleton(otherRecord.getId())),
                eq(LmsEnrollmentDO.PLAN_ID_NONE));
        assertNotNull(getLessonRecord(enrollment, lesson));
        assertEquals(1, enrollmentMapper.selectById(enrollment.getId()).getFinishedLessonCount());
    }

    @Test
    public void testResetLessonRecord_invalid() {
        // mock 数据：学员视角试学的选课、已退课的选课，都有课时记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO preview = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);
        LmsEnrollmentDO withdrawn = createEnrollment(OTHER_STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(withdrawn.getId())
                .setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        learnService.getOrCreateLessonRecord(preview, lesson);
        learnService.getOrCreateLessonRecord(withdrawn, lesson);

        // 调用，并断言异常
        assertServiceException(() -> learnService.resetLessonRecord(new LmsLessonRecordResetReqVO()
                .setEnrollmentId(preview.getId()).setLessonId(lesson.getId())), ENROLLMENT_NOT_EXISTS);
        assertServiceException(() -> learnService.resetLessonRecord(new LmsLessonRecordResetReqVO()
                .setEnrollmentId(withdrawn.getId()).setLessonId(lesson.getId())), ENROLLMENT_WITHDRAWN);
        assertServiceException(() -> learnService.resetLessonRecord(new LmsLessonRecordResetReqVO()
                .setEnrollmentId(1024L).setLessonId(lesson.getId())), ENROLLMENT_NOT_EXISTS);
        // 断言：课时记录都未删除
        assertNotNull(getLessonRecord(preview, lesson));
        assertNotNull(getLessonRecord(withdrawn, lesson));
    }

    @Test
    public void testValidateLessonAccess_lessonNotInCourse() {
        // mock 数据：课时属于其他课程
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, createCourse().getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        LmsCourseLessonDO otherLesson = createLesson(createCourse().getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用，并断言异常
        assertServiceException(() -> learnService.validateLessonAccess(enrollment.getId(), otherLesson.getId(), STUDENT_ID),
                LESSON_NOT_EXISTS);
    }

    @Test
    public void testCompleteLesson_sequentialLocked() {
        // mock 数据：按顺序学习的课程
        LmsCourseDO course = createCourse(new LmsCourseDO().setSequential(true));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：前面的课时未完成
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), second.getId(), STUDENT_ID),
                LESSON_RECORD_LOCKED);
        // 断言：没有生成学习记录
        assertEquals(0, lessonRecordMapper.selectCount());

        // 调用：按顺序完成
        learnService.completeLesson(enrollment.getId(), first.getId(), STUDENT_ID);
        learnService.completeLesson(enrollment.getId(), second.getId(), STUDENT_ID);
        // 断言：选课完成
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
    }

    @Test
    public void testGetLearn_locked() {
        // mock 数据：按顺序学习的课程，已完成第一个课时
        LmsCourseDO course = createCourse(new LmsCourseDO().setSequential(true));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsCourseLessonDO third = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 3);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.completeLesson(enrollment.getId(), first.getId(), STUDENT_ID);

        // 调用
        LmsLearnRespBO respBO = learnService.getLearn(enrollment.getId(), STUDENT_ID);
        // 断言：返回大纲与学习记录
        assertEquals(enrollment.getId(), respBO.getEnrollment().getId());
        assertEquals(course.getId(), respBO.getCourse().getId());
        assertEquals(3, respBO.getChapters().size());
        assertEquals(Arrays.asList(first.getId(), second.getId(), third.getId()),
                convertList(respBO.getLessons(), LmsCourseLessonDO::getId));
        assertEquals(Collections.singletonList(first.getId()), convertList(respBO.getRecords(), LmsLessonRecordDO::getLessonId));
        // 断言：只有第三个课时未解锁
        assertEquals(Collections.singleton(third.getId()), respBO.getLockedLessonIds());
    }

    @Test
    public void testValidateLessonAccess_draft() {
        // mock 数据：草稿课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO draft = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPublished(false));
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：草稿课时按不存在处理
        assertServiceException(() -> learnService.validateLessonAccess(enrollment.getId(), draft.getId(), STUDENT_ID),
                LESSON_NOT_EXISTS);

        // 调用，并断言异常：草稿课时无法完成
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), draft.getId(), STUDENT_ID),
                LESSON_NOT_EXISTS);
        // 断言：没有生成学习记录
        assertEquals(0, lessonRecordMapper.selectCount());
    }

    @Test
    public void testGetLearn_draftHidden() {
        // mock 数据：按顺序学习的课程，中间的课时为草稿
        LmsCourseDO course = createCourse(new LmsCourseDO().setSequential(true));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO draft = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPublished(false));
        LmsCourseLessonDO third = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 3);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用
        LmsLearnRespBO respBO = learnService.getLearn(enrollment.getId(), STUDENT_ID);
        // 断言：大纲不包含草稿课时，草稿课时也不参与解锁计算
        assertEquals(Arrays.asList(first.getId(), third.getId()), convertList(respBO.getLessons(), LmsCourseLessonDO::getId));
        assertEquals(Collections.singleton(third.getId()), respBO.getLockedLessonIds());

        // 调用：完成全部已发布课时
        learnService.completeLesson(enrollment.getId(), first.getId(), STUDENT_ID);
        learnService.completeLesson(enrollment.getId(), third.getId(), STUDENT_ID);
        // 断言：草稿课时不计入进度，选课完成
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), dbEnrollment.getStatus());
        assertEquals(2, dbEnrollment.getFinishedLessonCount());
    }

    @Test
    public void testHeartbeat_success() {
        // mock 数据：200 秒的视频，不允许拖动与倍速
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：首次上报
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 15, 15), STUDENT_ID);
        // 断言：选课变为学习中
        assertFalse(respBO.getRecord().getFinished());
        assertEquals(15, respBO.getRecord().getMaxWatchedPosition());
        assertProgress("7.5", respBO.getRecord().getProgress());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), respBO.getEnrollment().getStatus());

        // mock 数据：距离上次心跳 15 秒
        updateLastHeartbeatTime(15);

        // 调用：继续上报
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 30, 15), STUDENT_ID);
        // 断言：最远位置、有效时长与续播位置都向前推进
        assertProgress("15", respBO.getRecord().getProgress());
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
        // mock 数据：刚上报过心跳
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, lesson, 15, 15), STUDENT_ID);
        updateLastHeartbeatTime(0);

        // 调用：立即再次上报
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 60, 45), STUDENT_ID);
        // 断言：按真实经过的时间封顶，有效时长与最远位置都不推进
        assertEquals(15, respBO.getRecord().getMaxWatchedPosition());
        assertRecord(enrollment, lesson, 15, 15, 15);
    }

    @Test
    public void testHeartbeat_clockBackward() {
        // mock 数据：时钟回拨，上次心跳时间晚于当前时间 60 秒
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, lesson, 15, 15), STUDENT_ID);
        updateLastHeartbeatTime(-60);

        // 调用
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 30, 15), STUDENT_ID);
        // 断言：有效时长与学习进度都不倒退
        assertProgress("7.5", respBO.getRecord().getProgress());
        assertRecord(enrollment, lesson, 15, 15, 15);
    }

    @Test
    public void testHeartbeat_repeatBeginning() {
        for (Boolean allowDrag : Arrays.asList(true, false)) {
            // mock 数据
            LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(allowDrag).setAllowSpeed(false));
            LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
            LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

            // 调用：重复观看前 10 秒
            for (int i = 0; i < 5; i++) {
                updateLastHeartbeatTime(10);
                learnService.heartbeat(buildHeartbeat(enrollment, lesson, 10, 10), STUDENT_ID);
            }
            // 断言：有效时长累加，但学习进度停留在最远位置
            assertRecord(enrollment, lesson, 50, 10, 10);
            assertProgress("5", getLessonRecord(enrollment, lesson).getProgress());
        }
    }

    @Test
    public void testHeartbeat_dragDenied() {
        // mock 数据：不允许拖动
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：观看 10 秒后，拖到 130 秒
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 130, 10), STUDENT_ID);
        // 断言：位置截断到观看秒数加 5 秒容差，续播位置也不前进到 130 秒；进度只按有效时长计算
        assertEquals(15, respBO.getRecord().getMaxWatchedPosition());
        assertProgress("5", respBO.getRecord().getProgress());
        assertRecord(enrollment, lesson, 10, 15, 15);
    }

    @Test
    public void testHeartbeat_dragDeniedNotAccelerate() {
        // mock 数据：不允许拖动与倍速，已观看 10 秒
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, lesson, 10, 10), STUDENT_ID);

        // 调用：每 5 秒上报一次，播放位置每次都多前进 5 秒容差
        for (int i = 1; i <= 10; i++) {
            updateLastHeartbeatTime(5);
            learnService.heartbeat(buildHeartbeat(enrollment, lesson, 10 + i * 10, 5), STUDENT_ID);
        }
        // 断言：最远位置累加了容差，但进度按有效时长计算，不会以 2 倍速完课
        assertRecord(enrollment, lesson, 60, 110, 110);
        assertProgress("30", getLessonRecord(enrollment, lesson).getProgress());
    }

    @Test
    public void testHeartbeat_dragToEnd() {
        // mock 数据：允许拖动与倍速
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(true));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：首次直接拖到片尾，并上报全部时长
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 200, 200), STUDENT_ID);
        // 断言：最远位置到达片尾，但有效时长只按 30 秒、2 倍速累加，不会完课
        assertFalse(respBO.getRecord().getFinished());
        assertProgress("30", respBO.getRecord().getProgress());
        assertRecord(enrollment, lesson, 60, 200, 200);

        // mock 数据：离开很久
        updateLastHeartbeatTime(3600);

        // 调用：再次上报
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 200, 200), STUDENT_ID);
        // 断言：单次时间增量最大为 60 秒，累加 120 秒后达到完课条件
        assertTrue(respBO.getRecord().getFinished());
        assertProgress("90", respBO.getRecord().getProgress());
    }

    @Test
    public void testHeartbeat_multipleLessons() {
        // mock 数据：同一学员的两个视频课时，已学习第一个课时
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(false));
        LmsCourseLessonDO first = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsCourseLessonDO second = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, first, 30, 30), STUDENT_ID);

        // 调用：切换到另一个课时
        learnService.heartbeat(buildHeartbeat(enrollment, second, 20, 20), STUDENT_ID);
        // 断言：按该课时自身的首次心跳计算
        assertRecord(enrollment, first, 30, 30, 30);
        assertRecord(enrollment, second, 20, 20, 20);

        // mock 数据：距离上次心跳 15 秒
        updateLastHeartbeatTime(15);

        // 调用：继续学习另一个课时
        learnService.heartbeat(buildHeartbeat(enrollment, second, 50, 30), STUDENT_ID);
        // 断言：只累加 15 秒，不影响第一个课时
        assertRecord(enrollment, first, 30, 30, 30);
        assertRecord(enrollment, second, 35, 50, 50);
        assertProgress("17.5", getLessonRecord(enrollment, second).getProgress());
    }

    @Test
    public void testHeartbeat_finishAndSettle() {
        // mock 数据：100 秒的视频，配置学分与证书，已学习 60 秒
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(true).setAllowSpeed(true).setCredit(new BigDecimal("2.5"))
                .setCertificateTemplateId(createCertificateTemplate().getId()).setCertificateValidDays(365));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 100, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, lesson, 60, 60), STUDENT_ID);
        updateLastHeartbeatTime(30);

        // 调用：进度达到 89%
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 89, 29), STUDENT_ID);
        // 断言：未完课，不入账
        assertProgress("89", respBO.getRecord().getProgress());
        assertFalse(respBO.getRecord().getFinished());
        assertEquals(0, creditRecordMapper.selectCount());

        // mock 数据：距离上次心跳 5 秒
        updateLastHeartbeatTime(5);

        // 调用：进度达到 90%
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 90, 1), STUDENT_ID);
        // 断言：课时、选课完成，学分入账并发证
        assertProgress("90", respBO.getRecord().getProgress());
        assertTrue(respBO.getRecord().getFinished());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), respBO.getEnrollment().getStatus());
        assertNotNull(getLessonRecord(enrollment, lesson).getFinishTime());
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertNotNull(dbEnrollment.getFinishTime());
        assertEquals(1, creditRecordMapper.selectCount());
        assertProgress("2.5", creditRecordMapper.selectByUserIdAndBizKey(STUDENT_ID, String.format(
                LmsCreditRecordDO.BIZ_KEY_COURSE_FORMAT, course.getId(), dbEnrollment.getFinishTime().getYear())).getCredit());
        assertNotNull(certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.COURSE.getType(), enrollment.getId()));

        // mock 数据：距离上次心跳 5 秒
        updateLastHeartbeatTime(5);

        // 调用：完课后重新观看
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, lesson, 5, 5), STUDENT_ID);
        // 断言：只更新续播位置，不重复入账与发证
        assertTrue(respBO.getRecord().getFinished());
        assertRecord(enrollment, lesson, 95, 90, 5);
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(1, certificateMapper.selectCount());
    }

    @Test
    public void testHeartbeat_notMedia() {
        // mock 数据：作业课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO homework = createLesson(course.getId(), LmsLessonTypeEnum.HOMEWORK, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：作业课时不支持上报学习进度
        assertServiceException(() -> learnService.heartbeat(buildHeartbeat(enrollment, homework, 10, 10), STUDENT_ID),
                LESSON_RECORD_TYPE_NOT_MEDIA);
        // 断言：没有生成学习记录
        assertEquals(0, lessonRecordMapper.selectCount());
    }

    @Test
    public void testHeartbeat_dwell() {
        // mock 数据：最低停留 100 秒的图文课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO article = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 100, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：首次上报 30 秒
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, article, 0, 30), STUDENT_ID);
        // 断言：只启动计时，不累计停留时长，避免首次上报任意秒数绕过停留要求
        assertFalse(respBO.getRecord().getFinished());
        assertProgress("0", respBO.getRecord().getProgress());
        assertRecord(enrollment, article, 0, 0, 0);
        assertNotNull(getLessonRecord(enrollment, article).getLastHeartbeatTime());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), respBO.getEnrollment().getStatus());

        // mock 数据：距离上次心跳 120 秒
        updateLastHeartbeatTime(120);

        // 调用：上报 90 秒
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, article, 0, 90), STUDENT_ID);
        // 断言：单次心跳最多累计 60 秒，固定 1 倍速
        assertProgress("60", respBO.getRecord().getProgress());
        assertRecord(enrollment, article, 60, 0, 0);

        // mock 数据：距离上次心跳 60 秒
        updateLastHeartbeatTime(60);

        // 调用：上报 50 秒，累计停留超过最低停留时长
        respBO = learnService.heartbeat(buildHeartbeat(enrollment, article, 0, 50), STUDENT_ID);
        // 断言：停留时长按真实停留累计，学习进度最高 99%，不自动完课
        assertProgress("99", respBO.getRecord().getProgress());
        assertFalse(respBO.getRecord().getFinished());
        assertRecord(enrollment, article, 110, 0, 0);
        assertFalse(getLessonRecord(enrollment, article).getFinished());
    }

    @Test
    public void testHeartbeat_pdfPosition() {
        // mock 数据：不限制停留时长的 PDF 课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO pdf = createLesson(course.getId(), LmsLessonTypeEnum.PDF, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：阅读到第 5 页
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 5, 0), STUDENT_ID);
        // 断言：保存阅读页码
        assertRecord(enrollment, pdf, 0, 5, 5);

        // 调用：翻回第 3 页
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 3, 0), STUDENT_ID);
        // 断言：续读页码回退，最远页码不变
        assertRecord(enrollment, pdf, 0, 5, 3);

        // 调用：只上报停留时长，页码为 0
        LmsLessonAccessRespBO respBO = learnService.heartbeat(buildHeartbeat(enrollment, pdf, 0, 0), STUDENT_ID);
        // 断言：保留已有页码，未设置最低停留时长时学习进度不变
        assertEquals(5, respBO.getRecord().getMaxWatchedPosition());
        assertProgress("0", respBO.getRecord().getProgress());
        assertRecord(enrollment, pdf, 0, 5, 3);
    }

    @Test
    public void testHeartbeat_pageTurnKeepStart() {
        // mock 数据：最低停留 60 秒的 PDF 课时，已启动计时 30 秒
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO pdf = createLesson(course.getId(), LmsLessonTypeEnum.PDF, 60, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 1, 0), STUDENT_ID);
        updateLastHeartbeatTime(30);
        LocalDateTime startTime = getLessonRecord(enrollment, pdf).getLastHeartbeatTime();

        // 调用：翻页触发 0 秒心跳
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 2, 0), STUDENT_ID);
        // 断言：只更新页码，不重置计时起点
        assertEquals(startTime, getLessonRecord(enrollment, pdf).getLastHeartbeatTime());
        assertRecord(enrollment, pdf, 0, 2, 2);

        // 调用：上报停留 30 秒
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 3, 30), STUDENT_ID);
        // 断言：按原计时起点累计，翻页前的停留不丢失，并推进计时起点
        assertRecord(enrollment, pdf, 30, 3, 3);
        assertNotEquals(startTime, getLessonRecord(enrollment, pdf).getLastHeartbeatTime());
    }

    @Test
    public void testHeartbeat_notOwner() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO video = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常
        assertServiceException(() -> learnService.heartbeat(buildHeartbeat(enrollment, video, 10, 10), OTHER_STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
        // 断言：没有生成学习记录
        assertEquals(0, lessonRecordMapper.selectCount());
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

        // 调用：首次完成
        learnService.completeLesson(enrollment.getId(), lesson.getId(), STUDENT_ID);
        // 断言：同步完成学分入账、计划结业与计划发证
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(LmsPlanUserStatusEnum.PASSED.getStatus(), planUserMapper.selectById(planUser.getId()).getStatus());
        assertNotNull(certificateMapper.selectBySourceTypeAndSourceId(
                LmsCertificateSourceTypeEnum.PLAN.getType(), planUser.getId()));

        // 调用：重复完成
        learnService.completeLesson(enrollment.getId(), lesson.getId(), STUDENT_ID);
        // 断言：不重复入账与发证
        assertEquals(1, creditRecordMapper.selectCount());
        assertEquals(1, certificateMapper.selectCount());
    }

    @Test
    public void testCompleteLesson_dwellNotEnough() {
        // mock 数据：最低停留 60 秒的 PDF 课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO pdf = createLesson(course.getId(), LmsLessonTypeEnum.PDF, 60, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：尚未停留
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), pdf.getId(), STUDENT_ID),
                LESSON_RECORD_DWELL_NOT_ENOUGH, 60);

        // mock 数据：启动计时后停留 40 秒
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 1, 0), STUDENT_ID);
        updateLastHeartbeatTime(40);
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 2, 40), STUDENT_ID);

        // 调用，并断言异常：还差 20 秒
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), pdf.getId(), STUDENT_ID),
                LESSON_RECORD_DWELL_NOT_ENOUGH, 20);
        // 断言：课时未完成
        assertFalse(getLessonRecord(enrollment, pdf).getFinished());

        // mock 数据：再停留 30 秒
        updateLastHeartbeatTime(30);
        learnService.heartbeat(buildHeartbeat(enrollment, pdf, 3, 30), STUDENT_ID);

        // 调用：停留已达标
        learnService.completeLesson(enrollment.getId(), pdf.getId(), STUDENT_ID);
        // 断言：课时完成，选课完成
        assertTrue(getLessonRecord(enrollment, pdf).getFinished());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
    }

    @Test
    public void testCompleteLesson_noDwellLimit() {
        // mock 数据：不限制停留时长的图文课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO article = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用：没有停留，直接申请完课
        learnService.completeLesson(enrollment.getId(), article.getId(), STUDENT_ID);
        // 断言：课时完成
        assertTrue(getLessonRecord(enrollment, article).getFinished());
    }

    @Test
    public void testCompleteLesson_typeDenied() {
        // mock 数据：视频与作业课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO video = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        LmsCourseLessonDO homework = createLesson(course.getId(), LmsLessonTypeEnum.HOMEWORK, 0, 2);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常：音视频不能直接申请完课
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), video.getId(), STUDENT_ID),
                LESSON_RECORD_TYPE_CANNOT_COMPLETE);

        // 调用，并断言异常：作业不能直接申请完课
        assertServiceException(() -> learnService.completeLesson(enrollment.getId(), homework.getId(), STUDENT_ID),
                LESSON_RECORD_TYPE_CANNOT_COMPLETE);
        // 断言：没有生成学习记录
        assertEquals(0, lessonRecordMapper.selectCount());
    }

    @Test
    public void testVerifyLessonRecord_success() {
        // mock 数据：视频课时只学习了一部分
        LmsCourseDO course = createCourse(new LmsCourseDO().setAllowDrag(false).setAllowSpeed(false));
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 200, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.heartbeat(buildHeartbeat(enrollment, lesson, 15, 15), STUDENT_ID);
        // 准备参数
        LmsLessonRecordVerifyReqVO verifyReqVO = buildVerifyReqVO(enrollment, lesson);

        // 调用
        learnService.verifyLessonRecord(verifyReqVO, ADMIN_ID);
        // 断言：课时完成并记录核销信息，保留真实的学习进度
        LmsLessonRecordDO record = getLessonRecord(enrollment, lesson);
        assertTrue(record.getFinished());
        assertEquals(ADMIN_ID, record.getVerifyUserId());
        assertEquals("线下已完成学习", record.getVerifyReason());
        assertNotNull(record.getVerifyTime());
        assertProgress("7.5", record.getProgress());
        // 断言：选课完成
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
    }

    @Test
    public void testVerifyLessonRecord_finished() {
        // mock 数据：课时已完成
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsEnrollmentDO enrollment = createEnrollment(STUDENT_ID, course.getId(), LmsEnrollmentDO.PLAN_ID_NONE);
        learnService.completeLesson(enrollment.getId(), lesson.getId(), STUDENT_ID);
        // 准备参数
        LmsLessonRecordVerifyReqVO verifyReqVO = buildVerifyReqVO(enrollment, lesson);

        // 调用，并断言异常
        assertServiceException(() -> learnService.verifyLessonRecord(verifyReqVO, ADMIN_ID), LESSON_RECORD_ALREADY_FINISHED);
        // 断言：没有记录核销信息
        assertNull(getLessonRecord(enrollment, lesson).getVerifyUserId());
    }

    @Test
    public void testGetLessonRecordPage() {
        // mock 数据：一条满足全部条件的观看记录
        LocalDateTime finishTime = LocalDateTime.of(2026, 12, 20, 10, 0);
        LmsLessonRecordDO record = createLessonRecord(new LmsLessonRecordDO().setFinished(true).setFinishTime(finishTime));
        // mock 数据：课程不匹配
        LmsLessonRecordDO otherCourseRecord = createLessonRecord(new LmsLessonRecordDO().setCourseId(2L)
                .setFinished(true).setFinishTime(finishTime));
        // mock 数据：课时不匹配
        LmsLessonRecordDO otherLessonRecord = createLessonRecord(new LmsLessonRecordDO().setLessonId(2L)
                .setFinished(true).setFinishTime(finishTime));
        // mock 数据：未完成
        LmsLessonRecordDO unfinishedRecord = createLessonRecord(new LmsLessonRecordDO().setUserId(OTHER_STUDENT_ID));
        // mock 数据：完成时间不在范围内
        LmsLessonRecordDO outOfRangeRecord = createLessonRecord(new LmsLessonRecordDO().setUserId(102L)
                .setFinished(true).setFinishTime(finishTime.minusDays(10)));
        // mock 数据：学员视角试学记录
        createLessonRecord(new LmsLessonRecordDO().setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW)
                .setFinished(true).setFinishTime(finishTime));
        // 准备参数
        LmsLessonRecordPageReqVO reqVO = new LmsLessonRecordPageReqVO().setCourseId(1L).setLessonId(1L).setFinished(true)
                .setFinishTime(new LocalDateTime[]{finishTime.minusDays(1), finishTime.plusDays(1)});

        // 调用
        PageResult<LmsLessonRecordDO> pageResult = learnService.getLessonRecordPage(reqVO);
        // 断言：只返回满足条件的非试学记录
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(record.getId()), convertList(pageResult.getList(), LmsLessonRecordDO::getId));

        // 调用：不带筛选条件
        PageResult<LmsLessonRecordDO> allResult = learnService.getLessonRecordPage(new LmsLessonRecordPageReqVO());
        // 断言：排除试学记录；最后心跳时间相同时按编号倒序
        assertEquals(5, allResult.getTotal());
        assertEquals(5, allResult.getList().size());
        assertEquals(Arrays.asList(outOfRangeRecord.getId(), unfinishedRecord.getId(), otherLessonRecord.getId(),
                otherCourseRecord.getId(), record.getId()), convertList(allResult.getList(), LmsLessonRecordDO::getId));
    }

    @Test
    public void testGetLessonRecordPage_nicknameAndDeptId() {
        // mock 数据：三名学员观看同一课时
        LmsLessonRecordDO record = createLessonRecord(new LmsLessonRecordDO());
        LmsLessonRecordDO otherRecord = createLessonRecord(new LmsLessonRecordDO().setUserId(OTHER_STUDENT_ID));
        LmsLessonRecordDO thirdRecord = createLessonRecord(new LmsLessonRecordDO().setUserId(102L));
        // mock 方法：昵称匹配前两名学员；部门及子部门下为后两名学员
        when(adminUserApi.getUserListByNickname(eq("张"))).thenReturn(Arrays.asList(
                new AdminUserRespDTO().setId(STUDENT_ID), new AdminUserRespDTO().setId(OTHER_STUDENT_ID)));
        when(deptApi.getChildDeptList(eq(DEPT_ID))).thenReturn(Collections.singletonList(new DeptRespDTO().setId(11L)));
        when(adminUserApi.getUserListByDeptIds(eq(new HashSet<>(Arrays.asList(DEPT_ID, 11L))))).thenReturn(Arrays.asList(
                new AdminUserRespDTO().setId(OTHER_STUDENT_ID), new AdminUserRespDTO().setId(102L)));

        // 调用：按昵称筛选
        PageResult<LmsLessonRecordDO> nicknameResult = learnService.getLessonRecordPage(new LmsLessonRecordPageReqVO().setNickname("张"));
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(record.getId(), otherRecord.getId())),
                convertSet(nicknameResult.getList(), LmsLessonRecordDO::getId));

        // 调用：按部门筛选，包含子部门
        PageResult<LmsLessonRecordDO> deptResult = learnService.getLessonRecordPage(new LmsLessonRecordPageReqVO().setDeptId(DEPT_ID));
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(otherRecord.getId(), thirdRecord.getId())),
                convertSet(deptResult.getList(), LmsLessonRecordDO::getId));

        // 调用：同时按昵称与部门筛选
        PageResult<LmsLessonRecordDO> bothResult = learnService.getLessonRecordPage(new LmsLessonRecordPageReqVO()
                .setNickname("张").setDeptId(DEPT_ID));
        // 断言：取交集
        assertEquals(Collections.singletonList(otherRecord.getId()), convertList(bothResult.getList(), LmsLessonRecordDO::getId));

        // 调用：昵称没有匹配的学员
        PageResult<LmsLessonRecordDO> emptyResult = learnService.getLessonRecordPage(new LmsLessonRecordPageReqVO().setNickname("无"));
        // 断言：返回空分页
        assertEquals(0, emptyResult.getTotal());
        assertTrue(emptyResult.getList().isEmpty());
    }

    @Test
    public void testGetDailyActivityCountMapByUserId() {
        LocalDateTime beginTime = LocalDateTime.of(2026, 10, 1, 0, 0);
        // mock 数据：同一天心跳与完课的记录、心跳与完课在不同日期的记录、未完成的记录
        createLessonRecord(new LmsLessonRecordDO().setLessonId(1L).setFinished(true)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 12, 20, 10, 0))
                .setFinishTime(LocalDateTime.of(2026, 12, 20, 11, 0)));
        createLessonRecord(new LmsLessonRecordDO().setLessonId(2L).setFinished(true)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 12, 21, 9, 0))
                .setFinishTime(LocalDateTime.of(2026, 12, 20, 15, 0)));
        createLessonRecord(new LmsLessonRecordDO().setLessonId(3L)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 12, 21, 10, 0)));
        // mock 数据：心跳在开始时间之前、完课在开始时间之后的记录
        createLessonRecord(new LmsLessonRecordDO().setLessonId(4L).setFinished(true)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 9, 1, 10, 0))
                .setFinishTime(LocalDateTime.of(2026, 10, 2, 10, 0)));
        // mock 数据：开始时间之前、学员视角试学、其他学员的记录不统计
        createLessonRecord(new LmsLessonRecordDO().setLessonId(5L)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 9, 30, 10, 0)));
        createLessonRecord(new LmsLessonRecordDO().setLessonId(6L).setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 12, 21, 10, 0)));
        createLessonRecord(new LmsLessonRecordDO().setLessonId(7L).setUserId(OTHER_STUDENT_ID)
                .setLastHeartbeatTime(LocalDateTime.of(2026, 12, 21, 10, 0)));

        // 调用
        Map<LocalDate, Integer> countMap = learnService.getDailyActivityCountMapByUserId(STUDENT_ID, beginTime);
        // 断言：同一记录在同一天只计 1 次，心跳日与完课日分别计数
        Map<LocalDate, Integer> expected = new HashMap<>();
        expected.put(LocalDate.of(2026, 10, 2), 1);
        expected.put(LocalDate.of(2026, 12, 20), 2);
        expected.put(LocalDate.of(2026, 12, 21), 2);
        assertEquals(expected, countMap);
    }

    @Test
    public void testGetLessonRecordStatMapByCourseIdAndEnrollmentIds() {
        // mock 数据：选课 1、2 在课时 1 的记录（1 条已完成），选课 2 在课时 2 的已完成记录
        createLessonRecord(new LmsLessonRecordDO().setEnrollmentId(1L).setLessonId(1L).setFinished(true));
        createLessonRecord(new LmsLessonRecordDO().setEnrollmentId(2L).setUserId(OTHER_STUDENT_ID).setLessonId(1L));
        createLessonRecord(new LmsLessonRecordDO().setEnrollmentId(2L).setUserId(OTHER_STUDENT_ID).setLessonId(2L).setFinished(true));
        // mock 数据：未指定的选课、其他课程的记录不统计
        createLessonRecord(new LmsLessonRecordDO().setEnrollmentId(3L).setUserId(102L).setLessonId(1L).setFinished(true));
        createLessonRecord(new LmsLessonRecordDO().setEnrollmentId(1L).setCourseId(2L).setLessonId(3L).setFinished(true));

        // 调用
        Map<Long, LmsLessonRecordStatRespBO> statMap = learnService.getLessonRecordStatMapByCourseIdAndEnrollmentIds(1L,
                Arrays.asList(1L, 2L));
        // 断言：按课时统计开始学习人数与完成人数
        assertEquals(new HashSet<>(Arrays.asList(1L, 2L)), statMap.keySet());
        assertEquals(2, statMap.get(1L).getStartedCount());
        assertEquals(1, statMap.get(1L).getFinishedCount());
        assertEquals(1, statMap.get(2L).getStartedCount());
        assertEquals(1, statMap.get(2L).getFinishedCount());

        // 调用：选课编号为空
        Map<Long, LmsLessonRecordStatRespBO> emptyMap = learnService.getLessonRecordStatMapByCourseIdAndEnrollmentIds(1L,
                Collections.emptyList());
        // 断言：返回空 Map
        assertTrue(emptyMap.isEmpty());
    }

    private LmsCourseDO createCourse() {
        return createCourse(new LmsCourseDO());
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        course.setName("安全生产").setCategoryIds(Collections.singletonList(1L)).setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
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

    /**
     * 创建观看记录；没有设置时，使用默认选课、学员、课程、课时，自主选课、未完成
     */
    private LmsLessonRecordDO createLessonRecord(LmsLessonRecordDO record) {
        if (record.getEnrollmentId() == null) {
            record.setEnrollmentId(1L);
        }
        if (record.getUserId() == null) {
            record.setUserId(STUDENT_ID);
        }
        if (record.getCourseId() == null) {
            record.setCourseId(1L);
        }
        if (record.getPlanId() == null) {
            record.setPlanId(LmsEnrollmentDO.PLAN_ID_NONE);
        }
        if (record.getLessonId() == null) {
            record.setLessonId(1L);
        }
        if (record.getFinished() == null) {
            record.setFinished(false);
        }
        lessonRecordMapper.insert(record);
        return record;
    }

    private LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan.setName("新员工培训").setOwnerUserId(1L).setDeptId(DEPT_ID)
                .setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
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

    /**
     * 修改全部课时的有效心跳时间，模拟距离上次心跳经过的秒数
     */
    private void updateLastHeartbeatTime(int secondsAgo) {
        LocalDateTime lastHeartbeatTime = LocalDateTime.now().minusSeconds(secondsAgo);
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectList();
        for (LmsLessonRecordDO record : records) {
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
                                                          Integer position, Integer watchedSeconds) {
        return new LmsPortalHeartbeatReqVO().setEnrollmentId(enrollment.getId()).setLessonId(lesson.getId())
                .setPosition(position).setWatchedSeconds(watchedSeconds);
    }

    private static LmsLessonRecordVerifyReqVO buildVerifyReqVO(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson) {
        return new LmsLessonRecordVerifyReqVO().setEnrollmentId(enrollment.getId()).setLessonId(lesson.getId())
                .setReason("线下已完成学习");
    }

}
