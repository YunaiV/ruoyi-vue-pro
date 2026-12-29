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

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()).setLessonCount(2);
        courseMapper.insert(course);
        return course;
    }

    private LmsCourseLessonDO createLesson(Long courseId, Integer sort) {
        // 每个课时使用独立的章节，按章节顺序排列
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId())
                .setName("课时" + sort).setType(LmsLessonTypeEnum.ARTICLE.getType()).setContent("课时内容")
                .setDuration(0).setSort(sort);
        lessonMapper.insert(lesson);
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

}
