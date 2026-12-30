package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteUpdateReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonNoteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsLessonNoteMapper;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * {@link LmsLessonNoteServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsLessonNoteServiceImpl.class)
public class LmsLessonNoteServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 选课编号
     */
    private static final Long ENROLLMENT_ID = 1L;
    /**
     * 课程编号
     */
    private static final Long COURSE_ID = 10L;
    /**
     * 其他课程编号
     */
    private static final Long OTHER_COURSE_ID = 11L;
    /**
     * 课时编号
     */
    private static final Long LESSON_ID = 20L;
    /**
     * 其他课时编号
     */
    private static final Long OTHER_LESSON_ID = 21L;

    @Resource
    private LmsLessonNoteServiceImpl lessonNoteService;

    @Resource
    private LmsLessonNoteMapper lessonNoteMapper;

    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private LmsCourseLessonService courseLessonService;

    @Test
    public void testCreateLessonNote_success() {
        // mock 数据：本人正常选课与课程内课时
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);
        // 准备参数：带音视频时间点的普通笔记，非法颜色
        LmsPortalNoteCreateReqVO reqVO = new LmsPortalNoteCreateReqVO().setEnrollmentId(ENROLLMENT_ID)
                .setLessonId(LESSON_ID).setContent("  这里讲的是重点  ").setColor("red").setVideoTime(125);

        // 调用
        Long id = lessonNoteService.createLessonNote(reqVO, STUDENT_ID);
        // 断言：内容去除首尾空白，非法颜色置空
        LmsLessonNoteDO note = lessonNoteMapper.selectById(id);
        assertEquals(STUDENT_ID, note.getUserId());
        assertEquals(COURSE_ID, note.getCourseId());
        assertEquals(LESSON_ID, note.getLessonId());
        assertEquals("这里讲的是重点", note.getContent());
        assertEquals("", note.getQuoteText());
        assertEquals("", note.getColor());
        assertEquals(125, note.getVideoTime());
    }

    @Test
    public void testCreateLessonNote_quoteDefaultColor() {
        // mock 数据：本人正常选课与课程内课时
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);
        // 准备参数：纯划词高亮，未指定颜色与时间点
        LmsPortalNoteCreateReqVO reqVO = new LmsPortalNoteCreateReqVO().setEnrollmentId(ENROLLMENT_ID)
                .setLessonId(LESSON_ID).setQuoteText("  安全生产责任制  ");

        // 调用
        Long id = lessonNoteService.createLessonNote(reqVO, STUDENT_ID);
        // 断言：默认黄色高亮，时间点为 0
        LmsLessonNoteDO note = lessonNoteMapper.selectById(id);
        assertEquals("", note.getContent());
        assertEquals("安全生产责任制", note.getQuoteText());
        assertEquals("yellow", note.getColor());
        assertEquals(0, note.getVideoTime());
    }

    @Test
    public void testCreateLessonNote_contentEmpty() {
        // mock 数据：本人正常选课与课程内课时
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);
        // 准备参数：笔记内容与划词摘录均为空白
        LmsPortalNoteCreateReqVO reqVO = new LmsPortalNoteCreateReqVO().setEnrollmentId(ENROLLMENT_ID)
                .setLessonId(LESSON_ID).setContent("   ").setQuoteText("");

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(reqVO, STUDENT_ID), LESSON_NOTE_CONTENT_EMPTY);
    }

    @Test
    public void testCreateLessonNote_enrollmentPreview() {
        // mock 数据：学员视角试学选课
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_PREVIEW, LmsEnrollmentStatusEnum.LEARNING.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(buildCreateReqVO(), STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testCreateLessonNote_enrollmentWithdrawn() {
        // mock 数据：已退课选课
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.WITHDRAWN.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(buildCreateReqVO(), STUDENT_ID),
                ENROLLMENT_WITHDRAWN);
    }

    @Test
    public void testCreateLessonNote_enrollmentNotOwn() {
        // mock 数据：他人的选课
        mockEnrollment(OTHER_STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING.getStatus());
        mockLesson(LESSON_ID, COURSE_ID);

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(buildCreateReqVO(), STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testCreateLessonNote_enrollmentNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(buildCreateReqVO(), STUDENT_ID),
                ENROLLMENT_NOT_EXISTS);
    }

    @Test
    public void testCreateLessonNote_lessonNotInCourse() {
        // mock 数据：课时属于其他课程
        mockEnrollment(STUDENT_ID, LmsEnrollmentDO.PLAN_ID_NONE, LmsEnrollmentStatusEnum.LEARNING.getStatus());
        mockLesson(LESSON_ID, OTHER_COURSE_ID);

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.createLessonNote(buildCreateReqVO(), STUDENT_ID),
                LESSON_NOT_EXISTS);
    }

    @Test
    public void testUpdateLessonNote_success() {
        // mock 数据
        LmsLessonNoteDO note = insertNote(STUDENT_ID, LESSON_ID, "旧内容", "划词原文", "yellow");
        // 准备参数：修改内容与颜色
        LmsPortalNoteUpdateReqVO reqVO = new LmsPortalNoteUpdateReqVO().setId(note.getId())
                .setContent("  新内容  ").setColor("blue");

        // 调用
        lessonNoteService.updateLessonNote(reqVO, STUDENT_ID);
        // 断言
        LmsLessonNoteDO dbNote = lessonNoteMapper.selectById(note.getId());
        assertEquals("新内容", dbNote.getContent());
        assertEquals("blue", dbNote.getColor());
        assertEquals("划词原文", dbNote.getQuoteText());

        // 调用：非法颜色置空
        lessonNoteService.updateLessonNote(reqVO.setColor("red"), STUDENT_ID);
        // 断言
        assertEquals("", lessonNoteMapper.selectById(note.getId()).getColor());

        // 调用：不传颜色时保持原颜色，且有划词摘录时允许清空内容
        lessonNoteMapper.updateById(new LmsLessonNoteDO().setId(note.getId()).setColor("green"));
        lessonNoteService.updateLessonNote(reqVO.setContent("").setColor(null), STUDENT_ID);
        // 断言
        dbNote = lessonNoteMapper.selectById(note.getId());
        assertEquals("", dbNote.getContent());
        assertEquals("green", dbNote.getColor());
    }

    @Test
    public void testUpdateLessonNote_notOwn() {
        // mock 数据：他人的笔记
        LmsLessonNoteDO note = insertNote(OTHER_STUDENT_ID, LESSON_ID, "他人内容", "", "");
        // 准备参数
        LmsPortalNoteUpdateReqVO reqVO = new LmsPortalNoteUpdateReqVO().setId(note.getId()).setContent("篡改");

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.updateLessonNote(reqVO, STUDENT_ID), LESSON_NOTE_NOT_EXISTS);
        // 断言：他人笔记未被修改
        assertEquals("他人内容", lessonNoteMapper.selectById(note.getId()).getContent());
    }

    @Test
    public void testUpdateLessonNote_contentEmpty() {
        // mock 数据：无划词摘录的普通笔记
        LmsLessonNoteDO note = insertNote(STUDENT_ID, LESSON_ID, "原内容", "", "");
        // 准备参数：清空内容
        LmsPortalNoteUpdateReqVO reqVO = new LmsPortalNoteUpdateReqVO().setId(note.getId()).setContent("  ");

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.updateLessonNote(reqVO, STUDENT_ID), LESSON_NOTE_CONTENT_EMPTY);
    }

    @Test
    public void testDeleteLessonNote_success() {
        // mock 数据
        LmsLessonNoteDO note = insertNote(STUDENT_ID, LESSON_ID, "内容", "", "");

        // 调用
        lessonNoteService.deleteLessonNote(note.getId(), STUDENT_ID);
        // 断言
        assertNull(lessonNoteMapper.selectById(note.getId()));
    }

    @Test
    public void testDeleteLessonNote_notOwn() {
        // mock 数据：他人的笔记
        LmsLessonNoteDO note = insertNote(OTHER_STUDENT_ID, LESSON_ID, "内容", "", "");

        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.deleteLessonNote(note.getId(), STUDENT_ID),
                LESSON_NOTE_NOT_EXISTS);
        // 断言：他人笔记未被删除
        assertNotNull(lessonNoteMapper.selectById(note.getId()));
    }

    @Test
    public void testDeleteLessonNote_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> lessonNoteService.deleteLessonNote(1024L, STUDENT_ID), LESSON_NOTE_NOT_EXISTS);
    }

    @Test
    public void testGetLessonNoteList() {
        // mock 数据
        LmsLessonNoteDO note01 = insertNote(STUDENT_ID, LESSON_ID, "笔记一", "", "");
        LmsLessonNoteDO note02 = insertNote(STUDENT_ID, OTHER_LESSON_ID, "笔记二", "", "");
        LmsLessonNoteDO note03 = insertNote(STUDENT_ID, LESSON_ID, "", "摘录三", "pink");
        insertNote(OTHER_STUDENT_ID, LESSON_ID, "他人笔记", "", ""); // 不匹配：他人
        lessonNoteMapper.insert(new LmsLessonNoteDO().setUserId(STUDENT_ID).setCourseId(OTHER_COURSE_ID)
                .setLessonId(LESSON_ID).setContent("其他课程").setQuoteText("").setColor("").setVideoTime(0)); // 不匹配：其他课程

        // 调用：按课程查询
        List<LmsLessonNoteDO> list = lessonNoteService.getLessonNoteList(STUDENT_ID, COURSE_ID, null);
        // 断言：仅本人该课程的笔记，按编号倒序
        assertEquals(3, list.size());
        assertEquals(note03.getId(), list.get(0).getId());
        assertEquals(note02.getId(), list.get(1).getId());
        assertEquals(note01.getId(), list.get(2).getId());

        // 调用：按课程 + 课时查询
        list = lessonNoteService.getLessonNoteList(STUDENT_ID, COURSE_ID, LESSON_ID);
        // 断言
        assertEquals(2, list.size());
        assertEquals(note03.getId(), list.get(0).getId());
        assertEquals("摘录三", list.get(0).getQuoteText());
        assertEquals(note01.getId(), list.get(1).getId());
        assertEquals("笔记一", list.get(1).getContent());
    }

    private void mockEnrollment(Long userId, Long planId, Integer status) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setId(ENROLLMENT_ID).setUserId(userId)
                .setCourseId(COURSE_ID).setPlanId(planId).setStatus(status);
        when(enrollmentService.getEnrollment(ENROLLMENT_ID)).thenReturn(enrollment);
    }

    private void mockLesson(Long lessonId, Long courseId) {
        when(courseLessonService.getLesson(lessonId)).thenReturn(new LmsCourseLessonDO().setId(lessonId).setCourseId(courseId));
    }

    private LmsPortalNoteCreateReqVO buildCreateReqVO() {
        return new LmsPortalNoteCreateReqVO().setEnrollmentId(ENROLLMENT_ID).setLessonId(LESSON_ID).setContent("笔记内容");
    }

    private LmsLessonNoteDO insertNote(Long userId, Long lessonId, String content, String quoteText, String color) {
        LmsLessonNoteDO note = new LmsLessonNoteDO().setUserId(userId).setCourseId(COURSE_ID).setLessonId(lessonId)
                .setContent(content).setQuoteText(quoteText).setColor(color).setVideoTime(0);
        lessonNoteMapper.insert(note);
        return note;
    }

}
