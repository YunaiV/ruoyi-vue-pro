package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsLessonRecordMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsHomeworkRecordMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnServiceImpl;
import cn.iocoder.yudao.module.lms.service.teaching.bo.LmsMyHomeworkRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsHomeworkServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsHomeworkServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsLearnServiceImpl.class, LmsEnrollmentServiceImpl.class,
        LmsCourseServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class})
public class LmsHomeworkServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 讲师用户编号
     */
    private static final Long TEACHER_ID = 200L;
    /**
     * 另一讲师用户编号
     */
    private static final Long OTHER_TEACHER_ID = 201L;

    @Resource
    private LmsHomeworkServiceImpl homeworkService;

    @Resource
    private LmsHomeworkRecordMapper homeworkRecordMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;
    @Resource
    private LmsLecturerMapper lecturerMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsLessonRecordMapper lessonRecordMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsCertificateService certificateService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    private LmsCourseLessonDO lesson;
    private LmsEnrollmentDO enrollment;

    @BeforeEach
    public void setUp() {
        // mock 数据：讲师名下的课程，只有一个作业课时，学员已选课
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(TEACHER_ID).setName("王老师")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus())
                .setLecturerIds(Collections.singletonList(lecturer.getId()));
        courseMapper.insert(course);
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(course.getId()).setName("章节1").setSort(1);
        chapterMapper.insert(chapter);
        lesson = new LmsCourseLessonDO().setCourseId(course.getId()).setChapterId(chapter.getId()).setName("课时1")
                .setType(LmsLessonTypeEnum.HOMEWORK.getType()).setContent("课时内容").setDuration(0).setSort(1);
        lessonMapper.insert(lesson);
        enrollment = new LmsEnrollmentDO().setUserId(STUDENT_ID).setDeptId(10L).setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                .setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        // mock 方法
        when(lecturerService.getLecturerListByUserId(eq(TEACHER_ID))).thenReturn(Collections.singletonList(lecturer));
    }

    @Test
    public void testSubmitHomework_success() {
        // 准备参数
        LmsFileSaveReqVO file = new LmsFileSaveReqVO().setName("a.pdf").setExtension("pdf").setFileSize(2048L)
                .setUrl("http://files.test/20261226/a.pdf");
        LmsPortalHomeworkSubmitReqVO submitReqVO = buildSubmitReqVO("作业")
                .setAttachments(Collections.singletonList(file));

        // 调用
        Long id = homeworkService.submitHomework(submitReqVO, STUDENT_ID);
        // 断言：保存提交内容与附件的原始地址
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals(STUDENT_ID, homework.getUserId());
        assertEquals("作业", homework.getContent());
        assertEquals("课时内容", homework.getQuestion());
        assertEquals(1, homework.getAttemptIndex());
        assertTrue(homework.getLatest());
        assertEquals(LmsHomeworkStatusEnum.PENDING.getStatus(), homework.getStatus());
        assertEquals(1, homework.getAttachments().size());
        LmsCourseDO.Attachment attachment = homework.getAttachments().get(0);
        assertEquals("a.pdf", attachment.getName());
        assertEquals("pdf", attachment.getExtension());
        assertEquals(2048L, attachment.getFileSize());
        assertEquals("http://files.test/20261226/a.pdf", attachment.getUrl());
        // 断言：选课变为学习中
        LmsEnrollmentDO dbEnrollment = enrollmentMapper.selectById(enrollment.getId());
        assertEquals(LmsEnrollmentStatusEnum.LEARNING.getStatus(), dbEnrollment.getStatus());
        assertEquals(lesson.getId(), dbEnrollment.getLastLessonId());
    }

    @Test
    public void testSubmitHomework_pending() {
        // mock 数据：已提交，待批改
        Long id = homeworkService.submitHomework(buildSubmitReqVO("第一次作业"), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.submitHomework(buildSubmitReqVO("重复提交"), STUDENT_ID),
                HOMEWORK_CANNOT_SUBMIT);
        // 断言：没有新的提交，原提交仍是最新一轮
        assertEquals(1, homeworkRecordMapper.selectCount());
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals("第一次作业", homework.getContent());
        assertTrue(homework.getLatest());
    }

    @Test
    public void testSubmitHomework_afterReject() {
        // mock 数据：第一轮作业已退回
        Long firstId = homeworkService.submitHomework(buildSubmitReqVO("第一次作业"), STUDENT_ID);
        homeworkService.rejectHomework(buildRejectReqVO(firstId), TEACHER_ID);

        // 调用
        Long secondId = homeworkService.submitHomework(buildSubmitReqVO("第二次作业"), STUDENT_ID);
        // 断言：新一轮为最新，旧一轮保留退回结果
        LmsHomeworkRecordDO second = homeworkRecordMapper.selectById(secondId);
        assertEquals(2, second.getAttemptIndex());
        assertTrue(second.getLatest());
        assertEquals(LmsHomeworkStatusEnum.PENDING.getStatus(), second.getStatus());
        LmsHomeworkRecordDO first = homeworkRecordMapper.selectById(firstId);
        assertFalse(first.getLatest());
        assertEquals(LmsHomeworkStatusEnum.REJECTED.getStatus(), first.getStatus());
    }

    @Test
    public void testSubmitHomework_approved() {
        // mock 数据：作业已通过
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);
        homeworkService.approveHomework(buildApproveReqVO(id), TEACHER_ID);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.submitHomework(buildSubmitReqVO("再次提交"), STUDENT_ID),
                HOMEWORK_CANNOT_SUBMIT);
        // 断言：没有新的提交
        assertEquals(1, homeworkRecordMapper.selectCount());
        assertTrue(homeworkRecordMapper.selectById(id).getLatest());
    }

    @Test
    public void testSubmitHomework_notOwner() {
        // 调用，并断言异常：他人的选课按不存在处理
        assertServiceException(() -> homeworkService.submitHomework(buildSubmitReqVO("作业"), OTHER_STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
        // 断言：没有生成作业与学习记录
        assertEquals(0, homeworkRecordMapper.selectCount());
        assertEquals(0, lessonRecordMapper.selectCount());
    }

    @Test
    public void testGetMyHomework() {
        // mock 数据：第一轮已退回，第二轮待批改
        Long firstId = homeworkService.submitHomework(buildSubmitReqVO("第一次作业"), STUDENT_ID);
        homeworkService.rejectHomework(buildRejectReqVO(firstId), TEACHER_ID);
        Long secondId = homeworkService.submitHomework(buildSubmitReqVO("第二次作业"), STUDENT_ID);

        // 调用
        LmsMyHomeworkRespBO respBO = homeworkService.getMyHomework(enrollment.getId(), lesson.getId(), STUDENT_ID);
        // 断言：按轮次倒序返回，待批改时不能提交
        assertEquals(lesson.getId(), respBO.getLesson().getId());
        assertFalse(respBO.getCanSubmit());
        assertEquals(Arrays.asList(secondId, firstId), convertList(respBO.getHistories(), LmsHomeworkRecordDO::getId));
    }

    @Test
    public void testGetMyHomework_empty() {
        // 调用
        LmsMyHomeworkRespBO respBO = homeworkService.getMyHomework(enrollment.getId(), lesson.getId(), STUDENT_ID);
        // 断言：没有提交过时，允许提交，且查询不生成学习记录
        assertTrue(respBO.getCanSubmit());
        assertTrue(respBO.getHistories().isEmpty());
        assertEquals(0, lessonRecordMapper.selectCount());
    }

    @Test
    public void testApproveHomework_success() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);

        // 调用
        homeworkService.approveHomework(buildApproveReqVO(id), TEACHER_ID);
        // 断言：记录批改结果
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals(LmsHomeworkStatusEnum.APPROVED.getStatus(), homework.getStatus());
        assertEquals(90, homework.getScore());
        assertEquals(TEACHER_ID, homework.getGraderUserId());
        assertNotNull(homework.getGradeTime());
        // 断言：课时与选课完成，并联动结算
        assertTrue(lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId()).getFinished());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
        verify(creditRecordService).createCourseCreditRecord(eq(enrollment.getId()));
        verify(certificateService).issueCourseCertificate(eq(enrollment.getId()));
    }

    @Test
    public void testApproveHomework_notPending() {
        // mock 数据：作业已通过
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);
        homeworkService.approveHomework(buildApproveReqVO(id), TEACHER_ID);
        // 准备参数
        LmsTeachingHomeworkApproveReqVO approveReqVO = buildApproveReqVO(id).setScore(60);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.approveHomework(approveReqVO, TEACHER_ID), HOMEWORK_STATUS_NOT_PENDING);
        // 断言：原批改结果未变
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals(LmsHomeworkStatusEnum.APPROVED.getStatus(), homework.getStatus());
        assertEquals(90, homework.getScore());
    }

    @Test
    public void testApproveHomework_notOwner() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.approveHomework(buildApproveReqVO(id), OTHER_TEACHER_ID),
                TEACHING_NOT_OWNER);
        // 断言：作业仍待批改，课时未完成
        assertHomeworkPending(id);
        assertFalse(lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId()).getFinished());
    }

    @Test
    public void testRejectHomework_success() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);

        // 调用
        homeworkService.rejectHomework(buildRejectReqVO(id), TEACHER_ID);
        // 断言：记录退回结果，课时仍未完成
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals(LmsHomeworkStatusEnum.REJECTED.getStatus(), homework.getStatus());
        assertEquals("请补充案例", homework.getComment());
        assertEquals(TEACHER_ID, homework.getGraderUserId());
        assertFalse(lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId()).getFinished());
        // 断言：通知学员
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(reqDTO -> STUDENT_ID.equals(reqDTO.getUserId())
                && LmsNotifyTemplateConstants.HOMEWORK_REJECT.equals(reqDTO.getTemplateCode())));
    }

    @Test
    public void testRejectHomework_notOwner() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.rejectHomework(buildRejectReqVO(id), OTHER_TEACHER_ID),
                TEACHING_NOT_OWNER);
        // 断言：作业仍待批改，且没有通知学员
        assertHomeworkPending(id);
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testGetHomework_notOwner() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.getHomework(id, OTHER_TEACHER_ID), TEACHING_NOT_OWNER);
    }

    @Test
    public void testGetHomeworkPage() {
        // mock 数据：第一轮已退回，第二轮待批改
        Long firstId = homeworkService.submitHomework(buildSubmitReqVO("第一次作业"), STUDENT_ID);
        homeworkService.rejectHomework(buildRejectReqVO(firstId), TEACHER_ID);
        Long secondId = homeworkService.submitHomework(buildSubmitReqVO("第二次作业"), STUDENT_ID);
        // 准备参数
        LmsTeachingHomeworkPageReqVO reqVO = new LmsTeachingHomeworkPageReqVO();

        // 调用：归属讲师查询
        PageResult<LmsHomeworkRecordDO> pageResult = homeworkService.getHomeworkPage(reqVO, TEACHER_ID);
        // 断言：默认只返回最新一轮
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(secondId), convertList(pageResult.getList(), LmsHomeworkRecordDO::getId));

        // 调用：非归属讲师查询
        pageResult = homeworkService.getHomeworkPage(reqVO, OTHER_TEACHER_ID);
        // 断言：没有数据
        assertEquals(0, pageResult.getTotal());
        assertTrue(pageResult.getList().isEmpty());
    }

    @Test
    public void testGetHomeworkPage_queryAll() {
        // mock 数据
        Long id = homeworkService.submitHomework(buildSubmitReqVO("作业"), STUDENT_ID);
        // mock 方法
        when(permissionApi.hasAnyPermissions(eq(OTHER_TEACHER_ID), eq(LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL)))
                .thenReturn(true);
        // 准备参数
        LmsTeachingHomeworkPageReqVO reqVO = new LmsTeachingHomeworkPageReqVO().setQueryAll(true);

        // 调用
        PageResult<LmsHomeworkRecordDO> pageResult = homeworkService.getHomeworkPage(reqVO, OTHER_TEACHER_ID);
        // 断言：有查看全部的权限时，返回非本人课程的作业
        assertEquals(1, pageResult.getTotal());
        assertEquals(Collections.singletonList(id), convertList(pageResult.getList(), LmsHomeworkRecordDO::getId));
    }

    @Test
    public void testGetHomeworkPage_queryAllDenied() {
        // 准备参数
        LmsTeachingHomeworkPageReqVO reqVO = new LmsTeachingHomeworkPageReqVO().setQueryAll(true);

        // 调用，并断言异常
        assertServiceException(() -> homeworkService.getHomeworkPage(reqVO, OTHER_TEACHER_ID), TEACHING_QUERY_ALL_DENIED);
    }

    private void assertHomeworkPending(Long id) {
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        assertEquals(LmsHomeworkStatusEnum.PENDING.getStatus(), homework.getStatus());
        assertNull(homework.getGraderUserId());
        assertNull(homework.getGradeTime());
    }

    private LmsPortalHomeworkSubmitReqVO buildSubmitReqVO(String content) {
        return new LmsPortalHomeworkSubmitReqVO().setEnrollmentId(enrollment.getId()).setLessonId(lesson.getId())
                .setContent(content);
    }

    private static LmsTeachingHomeworkApproveReqVO buildApproveReqVO(Long id) {
        return new LmsTeachingHomeworkApproveReqVO().setId(id).setScore(90);
    }

    private static LmsTeachingHomeworkRejectReqVO buildRejectReqVO(Long id) {
        return new LmsTeachingHomeworkRejectReqVO().setId(id).setComment("请补充案例");
    }

}
