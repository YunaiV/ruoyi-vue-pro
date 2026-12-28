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
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCourseLessonServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCourseLessonServiceImpl.class, LmsCourseChapterServiceImpl.class, LmsCourseServiceImpl.class,
        LmsLearnServiceImpl.class})
public class LmsCourseLessonServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsLearnService learnService;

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
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        // 准备参数
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson);

        // 调用
        Long id = courseLessonService.createLesson(reqVO);
        // 断言：排在章节最后，并重算课程的课时数
        assertEquals(lesson.getSort() + 1, lessonMapper.selectById(id).getSort());
        assertEquals(2, courseMapper.selectById(course.getId()).getLessonCount());

        // 调用，并断言：图文课时必须填写内容
        reqVO.setContent("");
        assertServiceException(() -> courseLessonService.createLesson(reqVO), LESSON_CONTENT_REQUIRED);
    }

    @Test
    public void testUpdateLesson_hasRecord() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        createLessonRecord(course, lesson);
        // 准备参数
        LmsCourseLessonSaveReqVO reqVO = buildSaveReqVO(lesson);
        reqVO.setId(lesson.getId());
        reqVO.setName("新名称");

        // 调用：不修改类型
        courseLessonService.updateLesson(reqVO);
        // 断言
        assertEquals("新名称", lessonMapper.selectById(lesson.getId()).getName());

        // 调用，并断言：已有学习记录，不允许修改类型
        reqVO.setType(LmsLessonTypeEnum.HOMEWORK.getType());
        assertServiceException(() -> courseLessonService.updateLesson(reqVO), LESSON_HAS_RECORD_CANNOT_CHANGE_TYPE);
    }

    @Test
    public void testDeleteLesson() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO learnedLesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        createLessonRecord(course, learnedLesson);
        // mock 方法：课程下有一个学习中的选课
        when(enrollmentService.getLearningEnrollmentListForUpdate(eq(course.getId())))
                .thenReturn(Collections.singletonList(new LmsEnrollmentDO().setId(1024L)));

        // 调用，并断言：已有学习记录，不允许删除，也不刷新选课进度
        assertServiceException(() -> courseLessonService.deleteLesson(learnedLesson.getId()), LESSON_HAS_RECORD_CANNOT_DELETE);
        verify(enrollmentService, never()).refreshEnrollmentProgress(any(), any());

        // 调用
        courseLessonService.deleteLesson(lesson.getId());
        // 断言：课时被删除，并重算课程的课时数
        assertNull(lessonMapper.selectById(lesson.getId()));
        assertEquals(1, courseMapper.selectById(course.getId()).getLessonCount());
        // 断言：刷新学习中的选课进度
        verify(enrollmentService).refreshEnrollmentProgress(eq(1024L), isNull());
    }

    @Test
    public void testGetLessonList() {
        // mock 数据：先创建排在后面的课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用，并断言：按章节顺序排列
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(course.getId());
        assertEquals(Arrays.asList(lesson1.getId(), lesson2.getId()), convertList(lessons, LmsCourseLessonDO::getId));
        // 调用，并断言：按章节分组
        Map<Long, List<LmsCourseLessonDO>> lessonListMap = courseLessonService.getLessonListMapByCourseId(course.getId());
        assertEquals(2, lessonListMap.size());
        assertEquals(lesson1.getId(), lessonListMap.get(lesson1.getChapterId()).get(0).getId());
        // 调用，并断言：按编号查询
        assertEquals(Collections.singleton(lesson1.getId()),
                courseLessonService.getLessonMap(Collections.singleton(lesson1.getId())).keySet());
        assertTrue(courseLessonService.getLessonMap(Collections.emptySet()).isEmpty());
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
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

    private void createLessonRecord(LmsCourseDO course, LmsCourseLessonDO lesson) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(100L).setDeptId(10L).setCourseId(course.getId())
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                .setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        learnService.getOrCreateLessonRecordForUpdate(enrollment, lesson);
    }

    private static LmsCourseLessonSaveReqVO buildSaveReqVO(LmsCourseLessonDO lesson) {
        LmsCourseLessonSaveReqVO reqVO = new LmsCourseLessonSaveReqVO();
        reqVO.setCourseId(lesson.getCourseId());
        reqVO.setChapterId(lesson.getChapterId());
        reqVO.setName("课时");
        reqVO.setType(lesson.getType());
        reqVO.setContent("课时内容");
        return reqVO;
    }

}
