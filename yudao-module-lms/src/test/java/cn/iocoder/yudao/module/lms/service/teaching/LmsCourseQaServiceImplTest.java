package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsCourseQaMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCourseQaServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCourseQaServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsLearnServiceImpl.class, LmsEnrollmentServiceImpl.class,
        LmsCourseServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class})
public class LmsCourseQaServiceImplTest extends BaseDbUnitTest {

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
    private LmsCourseQaServiceImpl courseQaService;

    @Resource
    private LmsCourseQaMapper courseQaMapper;
    @Resource
    private LmsCourseMapper courseMapper;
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
    @MockitoBean
    private LmsHomeworkService homeworkService;

    private LmsCourseDO course;
    private LmsEnrollmentDO enrollment;

    @BeforeEach
    public void setUp() {
        // mock 数据：讲师名下的课程，学员已选课
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(TEACHER_ID).setName("王老师")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L)).setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus())
                .setLecturerIds(Collections.singletonList(lecturer.getId()));
        courseMapper.insert(course);
        enrollment = createEnrollment(STUDENT_ID);
        // mock 方法
        when(lecturerService.getLecturerListByUserId(eq(TEACHER_ID))).thenReturn(Collections.singletonList(lecturer));
    }

    @Test
    public void testCreateQuestion_success() {
        // 调用
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        // 断言
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertEquals(course.getId(), question.getCourseId());
        assertEquals(LmsCourseQaDO.PARENT_ID_ROOT, question.getParentId());
        assertEquals(STUDENT_ID, question.getUserId());
        assertEquals("这里不太明白", question.getContent());
        assertFalse(question.getReplied());
        assertEquals(0, question.getReplyCount());
        assertNotNull(question.getLastAskTime());
    }

    @Test
    public void testCreateQuestion_followUp() {
        // mock 数据：已回复的提问
        Long id = createRepliedQuestion();

        // 调用
        Long followUpId = courseQaService.createQuestion(buildCreateReqVO(id), STUDENT_ID);
        // 断言：追问挂在原提问下，原提问重新待回复
        assertEquals(id, courseQaMapper.selectById(followUpId).getParentId());
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertFalse(question.getReplied());
        assertEquals(1, question.getReplyCount());
    }

    @Test
    public void testCreateQuestion_followUpNotOwner() {
        // mock 数据：已回复的提问，以及同一课程的其他学员
        Long id = createRepliedQuestion();
        LmsEnrollmentDO otherEnrollment = createEnrollment(OTHER_STUDENT_ID);
        // 准备参数
        LmsPortalQaCreateReqVO createReqVO = buildCreateReqVO(id).setEnrollmentId(otherEnrollment.getId());

        // 调用，并断言异常：不能追问他人的提问
        assertServiceException(() -> courseQaService.createQuestion(createReqVO, OTHER_STUDENT_ID), QA_NOT_EXISTS);
        // 断言：没有新增追问，原提问仍为已回复
        assertEquals(2, courseQaMapper.selectCount());
        assertTrue(courseQaMapper.selectById(id).getReplied());
    }

    @Test
    public void testDeleteQuestion_success() {
        // mock 数据：带追问的提问，以及另一条提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        Long followUpId = courseQaService.createQuestion(buildCreateReqVO(id), STUDENT_ID);
        Long otherId = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用
        courseQaService.deleteQuestion(id, STUDENT_ID);
        // 断言：提问与追问一并删除，不影响其他提问
        assertNull(courseQaMapper.selectById(id));
        assertNull(courseQaMapper.selectById(followUpId));
        assertNotNull(courseQaMapper.selectById(otherId));
    }

    @Test
    public void testDeleteQuestion_replied() {
        // mock 数据：已回复的提问
        Long id = createRepliedQuestion();

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.deleteQuestion(id, STUDENT_ID), QA_DELETE_REPLIED);
        // 断言：提问与回复都未删除
        assertEquals(2, courseQaMapper.selectCount());
    }

    @Test
    public void testDeleteQuestion_notOwner() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.deleteQuestion(id, OTHER_STUDENT_ID), QA_NOT_EXISTS);
        // 断言：提问未删除
        assertNotNull(courseQaMapper.selectById(id));
    }

    @Test
    public void testGetPortalQaPage() {
        // mock 数据：一条普通提问、一条置顶提问、一条隐藏提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        Long topId = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.updateQuestionTop(buildTopReqVO(topId, true), TEACHER_ID);
        Long hiddenId = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.updateQuestionHidden(buildHideReqVO(hiddenId, true), TEACHER_ID);
        // 准备参数
        LmsPortalQaPageReqVO reqVO = new LmsPortalQaPageReqVO().setEnrollmentId(enrollment.getId());

        // 调用
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getPortalQaPage(reqVO, STUDENT_ID);
        // 断言：置顶的排在前面，不返回隐藏的提问
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(topId, id), convertList(pageResult.getList(), LmsCourseQaDO::getId));
    }

    @Test
    public void testGetTeachingQaPage() {
        // mock 数据：一条已答复，一条待答复
        Long repliedId = createRepliedQuestion();
        Long pendingId = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用，并断言：没有答复条件时，待答复的排在前面
        assertTeachingQaPage(new LmsTeachingQaPageReqVO(), TEACHER_ID, Arrays.asList(pendingId, repliedId));

        // 调用，并断言：只查询已答复
        assertTeachingQaPage(new LmsTeachingQaPageReqVO().setReplied(true), TEACHER_ID, Collections.singletonList(repliedId));

        // 调用，并断言：只查询待答复
        assertTeachingQaPage(new LmsTeachingQaPageReqVO().setReplied(false), TEACHER_ID, Collections.singletonList(pendingId));

        // 调用，并断言：非归属讲师没有数据
        assertTeachingQaPage(new LmsTeachingQaPageReqVO(), OTHER_TEACHER_ID, Collections.emptyList());
    }

    @Test
    public void testGetTeachingQaPage_queryAll() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        // mock 方法
        when(permissionApi.hasAnyPermissions(eq(OTHER_TEACHER_ID), eq(LmsPermissionConstants.TEACHING_QA_QUERY_ALL)))
                .thenReturn(true);

        // 调用，并断言：有查看全部的权限时，返回非本人课程的提问
        assertTeachingQaPage(new LmsTeachingQaPageReqVO().setQueryAll(true), OTHER_TEACHER_ID, Collections.singletonList(id));
    }

    @Test
    public void testGetTeachingQaPage_queryAllDenied() {
        // 准备参数
        LmsTeachingQaPageReqVO reqVO = new LmsTeachingQaPageReqVO().setQueryAll(true);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.getTeachingQaPage(reqVO, OTHER_TEACHER_ID), TEACHING_QUERY_ALL_DENIED);
    }

    @Test
    public void testGetQaListByParentIds() {
        // mock 数据：一条提问有回复与追问，另一条提问也有回复
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        Long replyId = courseQaService.replyQuestion(buildReplyReqVO(id), TEACHER_ID);
        Long followUpId = courseQaService.createQuestion(buildCreateReqVO(id), STUDENT_ID);
        createRepliedQuestion();

        // 调用
        List<LmsCourseQaDO> list = courseQaService.getQaListByParentIds(Collections.singleton(id));
        // 断言：只返回该提问的回复与追问，按编号升序
        assertEquals(Arrays.asList(replyId, followUpId), convertList(list, LmsCourseQaDO::getId));
    }

    @Test
    public void testGetQaListByParentIds_empty() {
        // 调用
        List<LmsCourseQaDO> list = courseQaService.getQaListByParentIds(Collections.emptyList());
        // 断言
        assertTrue(list.isEmpty());
    }

    @Test
    public void testReplyQuestion_success() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用
        Long replyId = courseQaService.replyQuestion(buildReplyReqVO(id), TEACHER_ID);
        // 断言：插入教学方回复
        LmsCourseQaDO reply = courseQaMapper.selectById(replyId);
        assertEquals(id, reply.getParentId());
        assertEquals(TEACHER_ID, reply.getUserId());
        assertEquals("请看第二章", reply.getContent());
        assertTrue(reply.getLecturerReply());
        // 断言：提问变为已回复
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertTrue(question.getReplied());
        assertEquals(1, question.getReplyCount());
        // 断言：通知提问人
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(reqDTO -> STUDENT_ID.equals(reqDTO.getUserId())
                && LmsNotifyTemplateConstants.QA_REPLY.equals(reqDTO.getTemplateCode())));
    }

    @Test
    public void testReplyQuestion_notOwner() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.replyQuestion(buildReplyReqVO(id), OTHER_TEACHER_ID), TEACHING_NOT_OWNER);
        // 断言：没有新增回复，提问仍待回复，且没有通知提问人
        assertEquals(1, courseQaMapper.selectCount());
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertFalse(question.getReplied());
        assertEquals(0, question.getReplyCount());
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testReplyQuestion_assistant() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        // mock 方法：另一讲师是包含该课程的计划的协作者/助教
        LmsPlanDO plan = new LmsPlanDO().setId(1024L);
        when(planService.getPlanListByAssistantUserId(eq(OTHER_TEACHER_ID))).thenReturn(Collections.singletonList(plan));
        when(planService.getPlanCourseListByPlanIds(eq(Collections.singleton(plan.getId())))).thenReturn(Collections.singletonList(
                new LmsPlanCourseDO().setPlanId(plan.getId()).setCourseId(course.getId())));

        // 调用，并断言：协作者/助教可以看到该课程的提问
        assertTeachingQaPage(new LmsTeachingQaPageReqVO(), OTHER_TEACHER_ID, Collections.singletonList(id));

        // 调用：协作者/助教回复
        Long replyId = courseQaService.replyQuestion(buildReplyReqVO(id), OTHER_TEACHER_ID);
        // 断言：插入回复，提问变为已回复
        assertEquals(OTHER_TEACHER_ID, courseQaMapper.selectById(replyId).getUserId());
        assertTrue(courseQaMapper.selectById(id).getReplied());
    }

    @Test
    public void testReplyQuestion_hidden() {
        // mock 数据：已隐藏的提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.updateQuestionHidden(buildHideReqVO(id, true), TEACHER_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.replyQuestion(buildReplyReqVO(id), TEACHER_ID), QA_HIDDEN);
        // 断言：没有新增回复
        assertEquals(1, courseQaMapper.selectCount());
        assertFalse(courseQaMapper.selectById(id).getReplied());
    }

    @Test
    public void testUpdateQuestionTop_success() {
        // mock 数据：同一课程的两条提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        Long otherId = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用：置顶两条提问
        courseQaService.updateQuestionTop(buildTopReqVO(id, true), TEACHER_ID);
        courseQaService.updateQuestionTop(buildTopReqVO(otherId, true), TEACHER_ID);
        // 断言：置顶数量不受限制
        assertTrue(courseQaMapper.selectById(id).getTop());
        assertTrue(courseQaMapper.selectById(otherId).getTop());

        // 调用：取消其中一条的置顶
        courseQaService.updateQuestionTop(buildTopReqVO(id, false), TEACHER_ID);
        // 断言：不影响另一条提问
        assertFalse(courseQaMapper.selectById(id).getTop());
        assertTrue(courseQaMapper.selectById(otherId).getTop());
    }

    @Test
    public void testUpdateQuestionTop_notOwner() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.updateQuestionTop(buildTopReqVO(id, true), OTHER_TEACHER_ID),
                TEACHING_NOT_OWNER);
        // 断言：提问未置顶
        assertFalse(courseQaMapper.selectById(id).getTop());
    }

    @Test
    public void testUpdateQuestionTop_hidden() {
        // mock 数据：已隐藏的提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.updateQuestionHidden(buildHideReqVO(id, true), TEACHER_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.updateQuestionTop(buildTopReqVO(id, true), TEACHER_ID), QA_HIDDEN);
        // 断言：提问未置顶
        assertFalse(courseQaMapper.selectById(id).getTop());
    }

    @Test
    public void testUpdateQuestionHidden_success() {
        // mock 数据：已置顶的提问
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.updateQuestionTop(buildTopReqVO(id, true), TEACHER_ID);

        // 调用：隐藏
        courseQaService.updateQuestionHidden(buildHideReqVO(id, true), TEACHER_ID);
        // 断言：记录隐藏信息，并取消置顶
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertTrue(question.getHidden());
        assertFalse(question.getTop());
        assertEquals(TEACHER_ID, question.getHideUserId());
        assertNotNull(question.getHideTime());

        // 调用：恢复
        courseQaService.updateQuestionHidden(buildHideReqVO(id, false), TEACHER_ID);
        // 断言：清空隐藏信息，不恢复置顶
        question = courseQaMapper.selectById(id);
        assertFalse(question.getHidden());
        assertFalse(question.getTop());
        assertNull(question.getHideUserId());
        assertNull(question.getHideTime());
    }

    @Test
    public void testUpdateQuestionHidden_notOwner() {
        // mock 数据
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);

        // 调用，并断言异常
        assertServiceException(() -> courseQaService.updateQuestionHidden(buildHideReqVO(id, true), OTHER_TEACHER_ID),
                TEACHING_NOT_OWNER);
        // 断言：提问未隐藏
        LmsCourseQaDO question = courseQaMapper.selectById(id);
        assertFalse(question.getHidden());
        assertNull(question.getHideUserId());
    }

    @Test
    public void testUpdateQuestionHidden_notQuestion() {
        // mock 数据：提问的回复
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        Long replyId = courseQaService.replyQuestion(buildReplyReqVO(id), TEACHER_ID);

        // 调用，并断言异常：只支持隐藏提问
        assertServiceException(() -> courseQaService.updateQuestionHidden(buildHideReqVO(replyId, true), TEACHER_ID),
                QA_NOT_QUESTION);
        // 断言：回复未隐藏
        assertFalse(courseQaMapper.selectById(replyId).getHidden());
    }

    private void assertTeachingQaPage(LmsTeachingQaPageReqVO reqVO, Long userId, List<Long> expectedIds) {
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getTeachingQaPage(reqVO, userId);
        assertEquals(expectedIds.size(), pageResult.getTotal());
        assertEquals(expectedIds, convertList(pageResult.getList(), LmsCourseQaDO::getId));
    }

    private LmsEnrollmentDO createEnrollment(Long userId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(10L).setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                .setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    private Long createRepliedQuestion() {
        Long id = courseQaService.createQuestion(buildCreateReqVO(null), STUDENT_ID);
        courseQaService.replyQuestion(buildReplyReqVO(id), TEACHER_ID);
        return id;
    }

    private LmsPortalQaCreateReqVO buildCreateReqVO(Long parentId) {
        return new LmsPortalQaCreateReqVO().setEnrollmentId(enrollment.getId()).setParentId(parentId)
                .setContent("这里不太明白");
    }

    private static LmsTeachingQaReplyReqVO buildReplyReqVO(Long id) {
        return new LmsTeachingQaReplyReqVO().setId(id).setContent("请看第二章");
    }

    private static LmsTeachingQaTopReqVO buildTopReqVO(Long id, Boolean top) {
        return new LmsTeachingQaTopReqVO().setId(id).setTop(top);
    }

    private static LmsTeachingQaHideReqVO buildHideReqVO(Long id, Boolean hidden) {
        return new LmsTeachingQaHideReqVO().setId(id).setHidden(hidden);
    }

}
