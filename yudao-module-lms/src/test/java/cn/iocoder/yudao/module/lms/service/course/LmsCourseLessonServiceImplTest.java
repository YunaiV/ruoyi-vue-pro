package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnServiceImpl;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link LmsCourseLessonServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCourseLessonServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseServiceImpl.class,
        LmsLearnServiceImpl.class})
public class LmsCourseLessonServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCourseLessonServiceImpl courseLessonService;
    @Resource
    private LmsLearnServiceImpl learnService;

    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsHomeworkService homeworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateLesson() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson);

        // 调用
        Long id = courseLessonService.createLesson(reqVO);
        // 断言：排在章节最后，并增加课程的课时数
        assertEquals(lesson.getSort() + 1, lessonMapper.selectById(id).getSort());
        assertEquals(course.getLessonCount() + 1, courseMapper.selectById(course.getId()).getLessonCount());
        // 断言：刷新课程下的选课进度
        verify(enrollmentService).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testCreateLesson_draft() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：草稿课时
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setPublished(false);

        // 调用
        Long id = courseLessonService.createLesson(reqVO);
        // 断言：保存为草稿，不计入课程的课时数，也不刷新选课进度
        assertFalse(lessonMapper.selectById(id).getPublished());
        assertEquals(course.getLessonCount(), courseMapper.selectById(course.getId()).getLessonCount());
        verify(enrollmentService, never()).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testCreateLesson_duration() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：设置最低停留时长的 PDF、外链课时，未传时长的图文课时，以及设置时长的作业课时
        LmsCourseLessonSaveReqVO pdfReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.PDF.getType())
                .setUrl("lms/a.pdf").setDuration(120);
        LmsCourseLessonSaveReqVO linkReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.LINK.getType())
                .setUrl("https://www.iocoder.cn").setDuration(30);
        LmsCourseLessonSaveReqVO articleReqVO = buildSaveReqVO(lesson).setDuration(null);
        LmsCourseLessonSaveReqVO homeworkReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.HOMEWORK.getType())
                .setDuration(60);

        // 调用
        Long pdfId = courseLessonService.createLesson(pdfReqVO);
        Long linkId = courseLessonService.createLesson(linkReqVO);
        Long articleId = courseLessonService.createLesson(articleReqVO);
        Long homeworkId = courseLessonService.createLesson(homeworkReqVO);
        // 断言：PDF、外链保存最低停留时长；图文未传时默认 0（不限制）；作业强制为 0
        assertEquals(120, lessonMapper.selectById(pdfId).getDuration());
        assertEquals(30, lessonMapper.selectById(linkId).getDuration());
        assertEquals(0, lessonMapper.selectById(articleId).getDuration());
        assertEquals(0, lessonMapper.selectById(homeworkId).getDuration());
    }

    @Test
    public void testCreateLesson_preview() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：开启试看的图文课时、作业课时，以及未传试看的课时
        LmsCourseLessonSaveReqVO articleReqVO = buildSaveReqVO(lesson).setPreview(true);
        LmsCourseLessonSaveReqVO homeworkReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.HOMEWORK.getType())
                .setPreview(true);
        LmsCourseLessonSaveReqVO defaultReqVO = buildSaveReqVO(lesson);

        // 调用
        Long articleId = courseLessonService.createLesson(articleReqVO);
        Long homeworkId = courseLessonService.createLesson(homeworkReqVO);
        Long defaultId = courseLessonService.createLesson(defaultReqVO);
        // 断言：图文课时允许试看；作业课时强制不允许试看；未传时默认不允许试看、默认已发布
        assertTrue(lessonMapper.selectById(articleId).getPreview());
        assertFalse(lessonMapper.selectById(homeworkId).getPreview());
        LmsCourseLessonDO defaultLesson = lessonMapper.selectById(defaultId);
        assertFalse(defaultLesson.getPreview());
        assertTrue(defaultLesson.getPublished());
    }

    @Test
    public void testCreateLesson_completeOnSubmit() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：开启提交即完课的作业课时、图文课时，以及未传的作业课时
        LmsCourseLessonSaveReqVO homeworkReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.HOMEWORK.getType())
                .setCompleteOnSubmit(true);
        LmsCourseLessonSaveReqVO articleReqVO = buildSaveReqVO(lesson).setCompleteOnSubmit(true);
        LmsCourseLessonSaveReqVO defaultReqVO = buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.HOMEWORK.getType());

        // 调用
        Long homeworkId = courseLessonService.createLesson(homeworkReqVO);
        Long articleId = courseLessonService.createLesson(articleReqVO);
        Long defaultId = courseLessonService.createLesson(defaultReqVO);
        // 断言：作业课时保存提交即完课；非作业课时强制关闭；未传时默认关闭
        assertTrue(lessonMapper.selectById(homeworkId).getCompleteOnSubmit());
        assertFalse(lessonMapper.selectById(articleId).getCompleteOnSubmit());
        assertFalse(lessonMapper.selectById(defaultId).getCompleteOnSubmit());
    }

    @Test
    public void testUpdateLesson_publish() {
        // mock 数据：草稿课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1, false);
        // 准备参数：发布课时
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setPublished(true);

        // 调用
        courseLessonService.updateLesson(reqVO);
        // 断言：课时已发布，并增加课程的课时数
        assertTrue(lessonMapper.selectById(lesson.getId()).getPublished());
        assertEquals(course.getLessonCount() + 1, courseMapper.selectById(course.getId()).getLessonCount());
        // 断言：刷新课程下的选课进度
        verify(enrollmentService).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testUpdateLesson_unpublish() {
        // mock 数据：已发布课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：转为草稿
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setPublished(false);

        // 调用
        courseLessonService.updateLesson(reqVO);
        // 断言：课时转为草稿，并减少课程的课时数
        assertFalse(lessonMapper.selectById(lesson.getId()).getPublished());
        assertEquals(course.getLessonCount() - 1, courseMapper.selectById(course.getId()).getLessonCount());
        // 断言：刷新课程下的选课进度
        verify(enrollmentService).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testUpdateLesson_publishedUnchanged() {
        // mock 数据：已发布课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        // 准备参数：保持发布，开启试看
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setPublished(true).setPreview(true);

        // 调用
        courseLessonService.updateLesson(reqVO);
        // 断言：开启试看，课程的课时数不变，也不刷新选课进度
        assertTrue(lessonMapper.selectById(lesson.getId()).getPreview());
        assertEquals(course.getLessonCount(), courseMapper.selectById(course.getId()).getLessonCount());
        verify(enrollmentService, never()).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testUpdateLesson_success() {
        // mock 数据：已有学习记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        createLessonRecord(course, lesson);
        // 准备参数：不修改类型
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setName("新名称");

        // 调用
        courseLessonService.updateLesson(reqVO);
        // 断言：课时更新，显示顺序不变
        LmsCourseLessonDO dbLesson = lessonMapper.selectById(lesson.getId());
        assertEquals("新名称", dbLesson.getName());
        assertEquals(lesson.getSort(), dbLesson.getSort());
    }

    @Test
    public void testUpdateLesson_hasRecord() {
        // mock 数据：已有学习记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        createLessonRecord(course, lesson);
        // 准备参数：修改类型
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId())
                .setType(LmsLessonTypeEnum.HOMEWORK.getType());

        // 调用，并断言异常
        assertServiceException(() -> courseLessonService.updateLesson(reqVO), LESSON_HAS_RECORD_CANNOT_CHANGE_TYPE);
        // 断言：课时类型未变
        assertEquals(LmsLessonTypeEnum.ARTICLE.getType(), lessonMapper.selectById(lesson.getId()).getType());
    }

    @Test
    public void testUpdateLesson_completeOnSubmit() {
        // mock 数据：没有学习记录的作业课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createHomeworkLesson(course.getId());
        // 准备参数：开启提交即完课
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setCompleteOnSubmit(true);

        // 调用
        courseLessonService.updateLesson(reqVO);
        // 断言：没有学习记录时，允许修改作业完课方式
        assertTrue(lessonMapper.selectById(lesson.getId()).getCompleteOnSubmit());
    }

    @Test
    public void testUpdateLesson_hasRecordChangeCompletePolicy() {
        // mock 数据：已有学习记录的作业课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createHomeworkLesson(course.getId());
        createLessonRecord(course, lesson);
        // 准备参数：开启提交即完课
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setCompleteOnSubmit(true);

        // 调用，并断言异常
        assertServiceException(() -> courseLessonService.updateLesson(reqVO), LESSON_HAS_RECORD_CANNOT_CHANGE_COMPLETE_POLICY);
        // 断言：作业完课方式未变
        assertFalse(lessonMapper.selectById(lesson.getId()).getCompleteOnSubmit());

        // 准备参数：不修改作业完课方式，只修改名称
        LmsCourseLessonSaveReqVO nameReqVO = buildSaveReqVO(lesson).setId(lesson.getId()).setName("新名称");

        // 调用
        courseLessonService.updateLesson(nameReqVO);
        // 断言：其它字段仍可修改
        assertEquals("新名称", lessonMapper.selectById(lesson.getId()).getName());
    }

    @Test
    public void testDeleteLesson_success() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long id = createLesson(course.getId(), 1).getId();
        Long otherId = createLesson(course.getId(), 2).getId();

        // 调用
        courseLessonService.deleteLesson(id);
        // 断言：只删除指定的课时，并减少课程的课时数
        assertNull(lessonMapper.selectById(id));
        assertNotNull(lessonMapper.selectById(otherId));
        assertEquals(course.getLessonCount() - 1, courseMapper.selectById(course.getId()).getLessonCount());
        // 断言：刷新课程下的选课进度
        verify(enrollmentService).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testDeleteLesson_draft() {
        // mock 数据：草稿课时
        LmsCourseDO course = createCourse();
        Long id = createLesson(course.getId(), 1, false).getId();

        // 调用
        courseLessonService.deleteLesson(id);
        // 断言：删除课时，课程的课时数不变，也不刷新选课进度
        assertNull(lessonMapper.selectById(id));
        assertEquals(course.getLessonCount(), courseMapper.selectById(course.getId()).getLessonCount());
        verify(enrollmentService, never()).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testCreateLesson_totalDuration() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);

        // 调用：新增已发布的视频课时
        courseLessonService.createLesson(buildVideoSaveReqVO(lesson, 60));
        // 断言：计入课程总时长
        assertEquals(60, courseMapper.selectById(course.getId()).getTotalDuration());

        // 调用：新增草稿视频课时、设置最低停留时长的图文课时
        courseLessonService.createLesson(buildVideoSaveReqVO(lesson, 100).setPublished(false));
        courseLessonService.createLesson(buildSaveReqVO(lesson).setDuration(30));
        // 断言：草稿课时、非音视频课时不计入课程总时长
        assertEquals(60, courseMapper.selectById(course.getId()).getTotalDuration());
    }

    @Test
    public void testUpdateLesson_totalDuration() {
        // mock 数据：已发布的视频课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        Long id = courseLessonService.createLesson(buildVideoSaveReqVO(lesson, 60));
        LmsCourseLessonDO videoLesson = lessonMapper.selectById(id);

        // 调用：修改时长
        courseLessonService.updateLesson(buildVideoSaveReqVO(videoLesson, 90).setId(id));
        // 断言：课程总时长随之增加
        assertEquals(90, courseMapper.selectById(course.getId()).getTotalDuration());

        // 调用：转为草稿
        courseLessonService.updateLesson(buildVideoSaveReqVO(videoLesson, 90).setId(id).setPublished(false));
        // 断言：从课程总时长中扣除
        assertEquals(0, courseMapper.selectById(course.getId()).getTotalDuration());

        // 调用：重新发布
        courseLessonService.updateLesson(buildVideoSaveReqVO(videoLesson, 90).setId(id).setPublished(true));
        // 断言：重新计入课程总时长
        assertEquals(90, courseMapper.selectById(course.getId()).getTotalDuration());

        // 调用：改为 PDF 课时
        courseLessonService.updateLesson(buildSaveReqVO(videoLesson).setId(id).setType(LmsLessonTypeEnum.PDF.getType())
                .setUrl("lms/a.pdf").setDuration(90));
        // 断言：非音视频课时不计入课程总时长
        assertEquals(0, courseMapper.selectById(course.getId()).getTotalDuration());
    }

    @Test
    public void testDeleteLesson_totalDuration() {
        // mock 数据：已发布的视频课时、设置最低停留时长的图文课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        Long videoId = courseLessonService.createLesson(buildVideoSaveReqVO(lesson, 60));
        Long articleId = courseLessonService.createLesson(buildSaveReqVO(lesson).setDuration(30));

        // 调用：删除图文课时
        courseLessonService.deleteLesson(articleId);
        // 断言：课程总时长不变
        assertEquals(60, courseMapper.selectById(course.getId()).getTotalDuration());

        // 调用：删除视频课时
        courseLessonService.deleteLesson(videoId);
        // 断言：从课程总时长中扣除
        assertEquals(0, courseMapper.selectById(course.getId()).getTotalDuration());
    }

    @Test
    public void testDeleteLesson_hasRecord() {
        // mock 数据：已有学习记录
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        createLessonRecord(course, lesson);

        // 调用，并断言异常
        assertServiceException(() -> courseLessonService.deleteLesson(lesson.getId()), LESSON_HAS_RECORD_CANNOT_DELETE);
        // 断言：课时与课时数未变，也不刷新选课进度
        assertNotNull(lessonMapper.selectById(lesson.getId()));
        assertEquals(course.getLessonCount(), courseMapper.selectById(course.getId()).getLessonCount());
        verify(enrollmentService, never()).refreshEnrollmentListProgressByCourseId(eq(course.getId()));
    }

    @Test
    public void testGetLessonListByCourseId() {
        // mock 数据：先创建排在后面的课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), 2);
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        createLesson(createCourse().getId(), 1); // 课程不匹配

        // 调用
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonListByCourseId(course.getId());
        // 断言：按章节顺序排列
        assertEquals(Arrays.asList(lesson1.getId(), lesson2.getId()), convertList(lessons, LmsCourseLessonDO::getId));
    }

    @Test
    public void testGetLessonListMapByCourseId() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), 2);
        createLesson(createCourse().getId(), 1); // 课程不匹配

        // 调用
        Map<Long, List<LmsCourseLessonDO>> lessonListMap = courseLessonService.getLessonListMapByCourseId(course.getId());
        // 断言：按章节分组
        assertEquals(2, lessonListMap.size());
        assertEquals(Collections.singletonList(lesson1.getId()),
                convertList(lessonListMap.get(lesson1.getChapterId()), LmsCourseLessonDO::getId));
        assertEquals(Collections.singletonList(lesson2.getId()),
                convertList(lessonListMap.get(lesson2.getChapterId()), LmsCourseLessonDO::getId));
    }

    @Test
    public void testGetPublishedLessonListByCourseId() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        createLesson(course.getId(), 2, false); // 草稿课时
        LmsCourseLessonDO lesson3 = createLesson(course.getId(), 3);
        createLesson(createCourse().getId(), 1); // 课程不匹配

        // 调用
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(course.getId());
        // 断言：只返回已发布课时，按章节顺序排列
        assertEquals(Arrays.asList(lesson1.getId(), lesson3.getId()), convertList(lessons, LmsCourseLessonDO::getId));
    }

    @Test
    public void testGetPublishedLessonListMapByCourseId() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        createLesson(course.getId(), 2, false); // 草稿课时

        // 调用
        Map<Long, List<LmsCourseLessonDO>> lessonListMap = courseLessonService.getPublishedLessonListMapByCourseId(course.getId());
        // 断言：只按章节分组已发布课时
        assertEquals(Collections.singleton(lesson1.getChapterId()), lessonListMap.keySet());
        assertEquals(Collections.singletonList(lesson1.getId()),
                convertList(lessonListMap.get(lesson1.getChapterId()), LmsCourseLessonDO::getId));
    }

    @Test
    public void testValidatePreviewLesson_success() {
        // mock 数据：开启试看的课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(lesson.getId()).setPreview(true));

        // 调用
        LmsCourseLessonDO result = courseLessonService.validatePreviewLesson(course.getId(), lesson.getId());
        // 断言
        assertEquals(lesson.getId(), result.getId());
    }

    @Test
    public void testValidatePreviewLesson_notExists() {
        // mock 数据：其他课程开启试看的课时、开启试看的草稿课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO otherLesson = createLesson(createCourse().getId(), 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(otherLesson.getId()).setPreview(true));
        LmsCourseLessonDO draft = createLesson(course.getId(), 2, false);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPreview(true));

        // 调用，并断言异常：课时不存在
        assertServiceException(() -> courseLessonService.validatePreviewLesson(course.getId(), -1L), LESSON_NOT_EXISTS);

        // 调用，并断言异常：课时不属于该课程
        assertServiceException(() -> courseLessonService.validatePreviewLesson(course.getId(), otherLesson.getId()),
                LESSON_NOT_EXISTS);

        // 调用，并断言异常：草稿课时
        assertServiceException(() -> courseLessonService.validatePreviewLesson(course.getId(), draft.getId()),
                LESSON_NOT_EXISTS);
    }

    @Test
    public void testValidatePreviewLesson_notPreviewable() {
        // mock 数据：未开启试看的课时、开启试看的作业课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), 1);
        LmsCourseLessonDO homework = createLesson(course.getId(), 2);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(homework.getId())
                .setType(LmsLessonTypeEnum.HOMEWORK.getType()).setPreview(true));

        // 调用，并断言异常：未开启试看
        assertServiceException(() -> courseLessonService.validatePreviewLesson(course.getId(), lesson.getId()),
                LESSON_NOT_PREVIEWABLE);

        // 调用，并断言异常：作业课时
        assertServiceException(() -> courseLessonService.validatePreviewLesson(course.getId(), homework.getId()),
                LESSON_NOT_PREVIEWABLE);
    }

    @Test
    public void testGetLessonMap() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long id = createLesson(course.getId(), 1).getId();
        createLesson(course.getId(), 2); // 编号不匹配

        // 调用，并断言：只返回指定的课时
        assertEquals(Collections.singleton(id), courseLessonService.getLessonMap(Collections.singleton(id)).keySet());

        // 调用，并断言：编号为空时返回空 Map
        assertTrue(courseLessonService.getLessonMap(Collections.<Long>emptySet()).isEmpty());
    }

    @Test
    public void testSearchPublishedLessonList() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseDO otherCourse = createCourse();
        LmsCourseLessonDO nameLesson = createLesson(course.getId(), 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(nameLesson.getId()).setName("密码安全")); // 名称命中
        LmsCourseLessonDO contentLesson = createLesson(course.getId(), 2);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(contentLesson.getId())
                .setContent("<p>注意安全生产</p>")); // 正文命中
        LmsCourseLessonDO draftLesson = createLesson(course.getId(), 3, false);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draftLesson.getId()).setName("安全草稿")); // 草稿，不返回
        LmsCourseLessonDO notesLesson = createLesson(course.getId(), 4);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(notesLesson.getId())
                .setInstructorNotes("安全")); // 仅讲师备注命中，不检索
        LmsCourseLessonDO otherLesson = createLesson(otherCourse.getId(), 5);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(otherLesson.getId()).setName("安全")); // 其他课程，不返回

        // 调用
        List<LmsCourseLessonDO> list = courseLessonService.searchPublishedLessonList(
                Collections.singleton(course.getId()), "安全", 10);
        // 断言：只返回指定课程中已发布、名称或正文命中的课时，按编号倒序
        assertEquals(Arrays.asList(contentLesson.getId(), nameLesson.getId()), convertList(list, LmsCourseLessonDO::getId));

        // 调用
        List<LmsCourseLessonDO> limitList = courseLessonService.searchPublishedLessonList(
                Collections.singleton(course.getId()), "安全", 1);
        // 断言：按数量截取
        assertEquals(Collections.singletonList(contentLesson.getId()), convertList(limitList, LmsCourseLessonDO::getId));

        // 调用，并断言：课程编号为空时返回空列表
        assertTrue(courseLessonService.searchPublishedLessonList(Collections.emptySet(), "安全", 10).isEmpty());
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()).setLessonCount(2);
        courseMapper.insert(course);
        return course;
    }

    private LmsCourseLessonDO createLesson(Long courseId, Integer sort) {
        return createLesson(courseId, sort, true);
    }

    private LmsCourseLessonDO createLesson(Long courseId, Integer sort, Boolean published) {
        // 每个课时使用独立的章节，按章节顺序排列
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId())
                .setName("课时" + sort).setType(LmsLessonTypeEnum.ARTICLE.getType()).setContent("课时内容")
                .setDuration(0).setPublished(published).setSort(sort);
        lessonMapper.insert(lesson);
        return lesson;
    }

    private LmsCourseLessonDO createHomeworkLesson(Long courseId) {
        LmsCourseLessonDO lesson = createLesson(courseId, 1).setType(LmsLessonTypeEnum.HOMEWORK.getType());
        lessonMapper.updateById(lesson);
        return lesson;
    }

    private void createLessonRecord(LmsCourseDO course, LmsCourseLessonDO lesson) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(100L).setDeptId(10L).setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                .setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        learnService.getOrCreateLessonRecord(enrollment, lesson);
    }

    private static LmsCourseLessonSaveReqVO buildSaveReqVO(LmsCourseLessonDO lesson) {
        return new LmsCourseLessonSaveReqVO().setCourseId(lesson.getCourseId()).setChapterId(lesson.getChapterId())
                .setName("课时").setType(lesson.getType()).setContent("课时内容");
    }

    private static LmsCourseLessonSaveReqVO buildVideoSaveReqVO(LmsCourseLessonDO lesson, Integer duration) {
        return buildSaveReqVO(lesson).setType(LmsLessonTypeEnum.VIDEO.getType()).setUrl("lms/a.mp4").setDuration(duration);
    }

}
