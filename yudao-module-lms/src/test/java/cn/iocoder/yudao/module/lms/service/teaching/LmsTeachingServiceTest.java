package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsCourseQaMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsHomeworkRecordMapper;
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
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsHomeworkServiceImpl}、{@link LmsCourseQaServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsHomeworkServiceImpl.class, LmsCourseQaServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsLearnServiceImpl.class, LmsEnrollmentServiceImpl.class,
        LmsCourseServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class})
public class LmsTeachingServiceTest extends BaseDbUnitTest {

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;
    private static final Long TEACHER_ID = 200L;
    private static final Long OTHER_TEACHER_ID = 201L;

    @Resource
    private LmsHomeworkService homeworkService;
    @Resource
    private LmsCourseQaService courseQaService;

    @Resource
    private LmsHomeworkRecordMapper homeworkRecordMapper;
    @Resource
    private LmsCourseQaMapper courseQaMapper;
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

    private LmsCourseDO course;
    private LmsCourseLessonDO lesson;
    private LmsEnrollmentDO enrollment;

    @BeforeEach
    public void setUp() {
        // mock 数据：讲师名下的课程，只有一个作业课时，学员已选课
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(TEACHER_ID).setName("王老师")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        course = new LmsCourseDO().setName("安全生产").setCategoryId(1L).setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus())
                .setLecturerIds(Collections.singletonList(lecturer.getId()));
        courseMapper.insert(course);
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(course.getId()).setName("章节1").setSort(1);
        chapterMapper.insert(chapter);
        lesson = new LmsCourseLessonDO().setCourseId(course.getId()).setChapterId(chapter.getId()).setName("课时1")
                .setType(LmsLessonTypeEnum.HOMEWORK.getType()).setContent("课时内容").setDuration(0).setSort(1);
        lessonMapper.insert(lesson);
        enrollment = createEnrollment(STUDENT_ID, course.getId(), 0L);
        // mock 方法
        when(lecturerService.getLecturerListByUserId(eq(TEACHER_ID))).thenReturn(Collections.singletonList(lecturer));
    }

    @Test
    public void testHomework_rejectAndApprove() {
        // 提交后，待批改期间不能重复提交
        Long firstId = homeworkService.submitHomework(STUDENT_ID, buildSubmitReqVO("第一次作业"));
        assertServiceException(() -> homeworkService.submitHomework(STUDENT_ID, buildSubmitReqVO("重复提交")), HOMEWORK_CANNOT_SUBMIT);

        // 退回后通知学员，学员可再次提交
        LmsTeachingHomeworkRejectReqVO rejectReqVO = new LmsTeachingHomeworkRejectReqVO();
        rejectReqVO.setId(firstId);
        rejectReqVO.setComment("请补充案例");
        homeworkService.rejectHomework(TEACHER_ID, rejectReqVO);
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(any());
        Long secondId = homeworkService.submitHomework(STUDENT_ID, buildSubmitReqVO("第二次作业"));
        LmsHomeworkRecordDO second = homeworkRecordMapper.selectById(secondId);
        assertEquals(2, second.getAttemptIndex());
        assertTrue(second.getLatest());
        assertFalse(homeworkRecordMapper.selectById(firstId).getLatest());

        // 通过后课时与课程完成，不能重复批改、重复提交
        homeworkService.approveHomework(TEACHER_ID, buildApproveReqVO(secondId));
        assertEquals(LmsHomeworkStatusEnum.APPROVED.getStatus(), homeworkRecordMapper.selectById(secondId).getStatus());
        assertEquals(LmsEnrollmentStatusEnum.FINISHED.getStatus(), enrollmentMapper.selectById(enrollment.getId()).getStatus());
        assertServiceException(() -> homeworkService.approveHomework(TEACHER_ID, buildApproveReqVO(secondId)), HOMEWORK_STATUS_NOT_PENDING);
        assertServiceException(() -> homeworkService.submitHomework(STUDENT_ID, buildSubmitReqVO("再次提交")), HOMEWORK_CANNOT_SUBMIT);
    }

    @Test
    public void testHomework_permission() {
        Long id = homeworkService.submitHomework(STUDENT_ID, buildSubmitReqVO("作业"));
        LmsTeachingHomeworkPageReqVO reqVO = new LmsTeachingHomeworkPageReqVO();

        // 学员只能提交本人选课的作业，非归属讲师不能批改与查看
        assertServiceException(() -> homeworkService.submitHomework(OTHER_STUDENT_ID, buildSubmitReqVO("作业")), ENROLLMENT_NOT_EXISTS);
        assertServiceException(() -> homeworkService.approveHomework(OTHER_TEACHER_ID, buildApproveReqVO(id)), TEACHING_NOT_OWNER);
        assertServiceException(() -> homeworkService.getHomework(OTHER_TEACHER_ID, id), TEACHING_NOT_OWNER);
        assertEquals(1, homeworkService.getHomeworkPage(TEACHER_ID, reqVO).getTotal());
        assertEquals(0, homeworkService.getHomeworkPage(OTHER_TEACHER_ID, reqVO).getTotal());
        // 查看全部需要单独的权限
        reqVO.setQueryAll(true);
        assertServiceException(() -> homeworkService.getHomeworkPage(OTHER_TEACHER_ID, reqVO), TEACHING_QUERY_ALL_DENIED);
        when(permissionApi.hasAnyPermissions(OTHER_TEACHER_ID, LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL)).thenReturn(true);
        assertEquals(1, homeworkService.getHomeworkPage(OTHER_TEACHER_ID, reqVO).getTotal());
    }

    @Test
    public void testHomework_attachment() {
        // 准备参数
        String url = "http://files.test/20261226/a.pdf";
        LmsFileSaveReqVO file = new LmsFileSaveReqVO();
        file.setName("a.pdf");
        file.setExtension("pdf");
        file.setFileSize(2048L);
        file.setUrl(url);
        LmsPortalHomeworkSubmitReqVO submitReqVO = buildSubmitReqVO("作业");
        submitReqVO.setAttachments(Collections.singletonList(file));

        // 调用
        Long id = homeworkService.submitHomework(STUDENT_ID, submitReqVO);
        LmsPortalHomeworkRespVO homework = homeworkService.getMyHomework(STUDENT_ID, enrollment.getId(), lesson.getId());
        // 断言：学员端返回提交时的附件信息与原始地址
        LmsFileRespVO attachment = homework.getLatest().getAttachments().get(0);
        assertEquals("a.pdf", attachment.getName());
        assertEquals(2048L, attachment.getFileSize());
        assertEquals("pdf", attachment.getExtension());
        assertEquals(url, attachment.getUrl());
        // 断言：数据库保存原始地址
        assertEquals(url, homeworkRecordMapper.selectById(id).getAttachments().get(0).getUrl());
    }

    @Test
    public void testQa_replyAndFollowUp() {
        Long id = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));

        // 讲师回复后变为已回复
        courseQaService.replyQuestion(TEACHER_ID, buildReplyReqVO(id));
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertTrue(question.getReplied());
        assertEquals(1, question.getReplyCount());
        // 已有回复的提问不能删除
        assertServiceException(() -> courseQaService.deleteQuestion(STUDENT_ID, id), QA_DELETE_REPLIED);
        // 追问后重新待回复；他人不能追问
        courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(id));
        assertFalse(courseQaMapper.selectById(id).getReplied());
        LmsEnrollmentDO other = createEnrollment(OTHER_STUDENT_ID, course.getId(), 0L);
        LmsPortalQaCreateReqVO otherReqVO = buildQaReqVO(id);
        otherReqVO.setEnrollmentId(other.getId());
        assertServiceException(() -> courseQaService.createQuestion(OTHER_STUDENT_ID, otherReqVO), QA_NOT_EXISTS);
    }

    @Test
    public void testQa_permission() {
        Long id = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        LmsTeachingQaPageReqVO reqVO = new LmsTeachingQaPageReqVO();

        assertServiceException(() -> courseQaService.replyQuestion(OTHER_TEACHER_ID, buildReplyReqVO(id)), TEACHING_NOT_OWNER);
        assertServiceException(() -> courseQaService.deleteQuestion(OTHER_STUDENT_ID, id), QA_NOT_EXISTS);
        assertEquals(1, courseQaService.getTeachingQaPage(TEACHER_ID, reqVO).getTotal());
        assertEquals(0, courseQaService.getTeachingQaPage(OTHER_TEACHER_ID, reqVO).getTotal());
        reqVO.setQueryAll(true);
        assertServiceException(() -> courseQaService.getTeachingQaPage(OTHER_TEACHER_ID, reqVO), TEACHING_QUERY_ALL_DENIED);
    }

    @Test
    public void testUpdateQuestionTop() {
        // mock 数据：同一课程的 4 条提问
        for (int i = 0; i < 4; i++) {
            Long id = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
            LmsTeachingQaTopReqVO reqVO = new LmsTeachingQaTopReqVO();
            reqVO.setId(id);

            // 调用，并断言：置顶数量不受限制
            reqVO.setTop(true);
            courseQaService.updateQuestionTop(TEACHER_ID, reqVO);
            assertTrue(courseQaMapper.selectById(id).getTop());
        }

        // 调用，并断言：取消置顶
        LmsTeachingQaTopReqVO reqVO = new LmsTeachingQaTopReqVO();
        reqVO.setId(courseQaMapper.selectList().get(0).getId());
        reqVO.setTop(false);
        courseQaService.updateQuestionTop(TEACHER_ID, reqVO);
        assertFalse(courseQaMapper.selectById(reqVO.getId()).getTop());
    }

    @Test
    public void testBuildQaList() {
        // mock 数据：一条有回复，一条没有回复
        Long repliedId = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        courseQaService.replyQuestion(TEACHER_ID, buildReplyReqVO(repliedId));
        Long pendingId = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        // mock 方法
        AdminUserRespDTO student = new AdminUserRespDTO();
        student.setId(STUDENT_ID);
        student.setNickname("小明");
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.singletonMap(STUDENT_ID, student));

        // 调用
        List<LmsCourseQaRespVO> list = courseQaService.buildQaList(
                Arrays.asList(courseQaMapper.selectById(repliedId), courseQaMapper.selectById(pendingId)));
        // 断言：保持提问的顺序，并拼接昵称与回复
        assertEquals(Arrays.asList(repliedId, pendingId), convertList(list, LmsCourseQaRespVO::getId));
        assertEquals("小明", list.get(0).getNickname());
        assertEquals(1, list.get(0).getReplies().size());
        assertEquals("请看第二章", list.get(0).getReplies().get(0).getContent());
        assertTrue(list.get(1).getReplies().isEmpty());
        // 断言：没有提问时，返回空列表
        assertTrue(courseQaService.buildQaList(Collections.emptyList()).isEmpty());
    }

    @Test
    public void testGetTeachingQaPage_replied() {
        // mock 数据：一条已答复，一条待答复
        Long repliedId = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        courseQaService.replyQuestion(TEACHER_ID, buildReplyReqVO(repliedId));
        Long pendingId = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        // 准备参数
        LmsTeachingQaPageReqVO reqVO = new LmsTeachingQaPageReqVO();

        // 调用，并断言：没有答复条件时，待答复的排在前面
        assertEquals(Arrays.asList(pendingId, repliedId), convertList(
                courseQaService.getTeachingQaPage(TEACHER_ID, reqVO).getList(), LmsCourseQaDO::getId));

        // 调用，并断言：只查询已答复
        reqVO.setReplied(true);
        assertEquals(Collections.singletonList(repliedId), convertList(
                courseQaService.getTeachingQaPage(TEACHER_ID, reqVO).getList(), LmsCourseQaDO::getId));

        // 调用，并断言：只查询待答复
        reqVO.setReplied(false);
        assertEquals(Collections.singletonList(pendingId), convertList(
                courseQaService.getTeachingQaPage(TEACHER_ID, reqVO).getList(), LmsCourseQaDO::getId));
    }

    @Test
    public void testHideQuestion_reply() {
        // 准备参数：回复的编号
        Long id = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        LmsTeachingQaHideReqVO reqVO = new LmsTeachingQaHideReqVO();
        reqVO.setId(courseQaService.replyQuestion(TEACHER_ID, buildReplyReqVO(id)));
        reqVO.setHidden(true);

        // 调用，并断言异常：只支持隐藏提问
        assertServiceException(() -> courseQaService.hideQuestion(TEACHER_ID, reqVO), QA_NOT_QUESTION);
    }

    @Test
    public void testHideQuestion_restore() {
        // 准备参数
        Long id = courseQaService.createQuestion(STUDENT_ID, buildQaReqVO(null));
        LmsTeachingQaHideReqVO reqVO = new LmsTeachingQaHideReqVO();
        reqVO.setId(id);
        reqVO.setHidden(true);

        // 调用，并断言：隐藏
        courseQaService.hideQuestion(TEACHER_ID, reqVO);
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertTrue(question.getHidden());
        assertEquals(TEACHER_ID, question.getHideUserId());
        assertNotNull(question.getHideTime());

        // 调用，并断言：恢复后，清空隐藏信息
        reqVO.setHidden(false);
        courseQaService.hideQuestion(TEACHER_ID, reqVO);
        question = courseQaMapper.selectById(id);
        assertFalse(question.getHidden());
        assertNull(question.getHideUserId());
        assertNull(question.getHideTime());
    }

    private LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(10L).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private LmsPortalHomeworkSubmitReqVO buildSubmitReqVO(String content) {
        LmsPortalHomeworkSubmitReqVO reqVO = new LmsPortalHomeworkSubmitReqVO();
        reqVO.setEnrollmentId(enrollment.getId());
        reqVO.setLessonId(lesson.getId());
        reqVO.setContent(content);
        return reqVO;
    }

    private static LmsTeachingHomeworkApproveReqVO buildApproveReqVO(Long id) {
        LmsTeachingHomeworkApproveReqVO reqVO = new LmsTeachingHomeworkApproveReqVO();
        reqVO.setId(id);
        reqVO.setScore(90);
        return reqVO;
    }

    private LmsPortalQaCreateReqVO buildQaReqVO(Long parentId) {
        LmsPortalQaCreateReqVO reqVO = new LmsPortalQaCreateReqVO();
        reqVO.setEnrollmentId(enrollment.getId());
        reqVO.setParentId(parentId);
        reqVO.setContent("这里不太明白");
        return reqVO;
    }

    private static LmsTeachingQaReplyReqVO buildReplyReqVO(Long id) {
        LmsTeachingQaReplyReqVO reqVO = new LmsTeachingQaReplyReqVO();
        reqVO.setId(id);
        reqVO.setContent("请看第二章");
        return reqVO;
    }

}
