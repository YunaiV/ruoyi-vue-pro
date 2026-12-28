package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseOutlineSortReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsCourseChapterServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class, LmsCourseServiceImpl.class})
public class LmsCourseChapterServiceImplTest extends BaseDbUnitTest {

    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    private LmsCourseLessonService courseLessonService;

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

    @Test
    public void testCreateChapter() {
        // mock 数据
        LmsCourseDO course = createCourse();

        // 调用
        Long firstId = courseChapterService.createChapter(buildSaveReqVO(course.getId(), "第一章"));
        Long secondId = courseChapterService.createChapter(buildSaveReqVO(course.getId(), "第二章"));
        // 断言：新章节排在最后
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterList(course.getId());
        assertEquals(Arrays.asList(firstId, secondId), convertList(chapters, LmsCourseChapterDO::getId));
        assertEquals(Arrays.asList(0, 1), convertList(chapters, LmsCourseChapterDO::getSort));

        // 调用，并断言：课程不存在
        assertServiceException(() -> courseChapterService.createChapter(buildSaveReqVO(-1L, "第一章")), COURSE_NOT_EXISTS);
    }

    @Test
    public void testUpdateChapter() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseDO otherCourse = createCourse();
        Long id = courseChapterService.createChapter(buildSaveReqVO(course.getId(), "第一章"));

        // 调用，并断言：章节不属于该课程
        LmsCourseChapterSaveReqVO mismatchReqVO = buildSaveReqVO(otherCourse.getId(), "新名称");
        mismatchReqVO.setId(id);
        assertServiceException(() -> courseChapterService.updateChapter(mismatchReqVO), CHAPTER_COURSE_MISMATCH);

        // 调用
        LmsCourseChapterSaveReqVO reqVO = buildSaveReqVO(course.getId(), "新名称");
        reqVO.setId(id);
        courseChapterService.updateChapter(reqVO);
        // 断言
        assertEquals("新名称", chapterMapper.selectById(id).getName());
    }

    @Test
    public void testDeleteChapter() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用，并断言：章节不存在、章节下存在课时
        assertServiceException(() -> courseChapterService.deleteChapter(-1L), CHAPTER_NOT_EXISTS);
        assertServiceException(() -> courseChapterService.deleteChapter(lesson.getChapterId()), CHAPTER_HAS_LESSON);

        // 调用
        lessonMapper.deleteById(lesson.getId());
        courseChapterService.deleteChapter(lesson.getChapterId());
        // 断言
        assertNull(chapterMapper.selectById(lesson.getChapterId()));
    }

    @Test
    public void testUpdateOutlineSort() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);

        // 调用，并断言：缺少章节时，提示大纲已变化
        LmsCourseOutlineSortReqVO changedReqVO = new LmsCourseOutlineSortReqVO();
        changedReqVO.setCourseId(course.getId());
        changedReqVO.setChapters(Collections.singletonList(
                buildSortChapter(lesson1.getChapterId(), Arrays.asList(lesson1.getId(), lesson2.getId()))));
        assertServiceException(() -> courseChapterService.updateOutlineSort(changedReqVO), COURSE_OUTLINE_CHANGED);

        // 调用：交换章节，并把课时都移动到第二章
        LmsCourseOutlineSortReqVO reqVO = new LmsCourseOutlineSortReqVO();
        reqVO.setCourseId(course.getId());
        reqVO.setChapters(Arrays.asList(
                buildSortChapter(lesson2.getChapterId(), Arrays.asList(lesson2.getId(), lesson1.getId())),
                buildSortChapter(lesson1.getChapterId(), Collections.emptyList())));
        courseChapterService.updateOutlineSort(reqVO);
        // 断言
        assertEquals(Arrays.asList(lesson2.getChapterId(), lesson1.getChapterId()),
                convertList(courseChapterService.getChapterList(course.getId()), LmsCourseChapterDO::getId));
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(course.getId());
        assertEquals(Arrays.asList(lesson2.getId(), lesson1.getId()), convertList(lessons, LmsCourseLessonDO::getId));
        assertEquals(lesson2.getChapterId(), lessons.get(1).getChapterId());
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

    private static LmsCourseChapterSaveReqVO buildSaveReqVO(Long courseId, String name) {
        LmsCourseChapterSaveReqVO reqVO = new LmsCourseChapterSaveReqVO();
        reqVO.setCourseId(courseId);
        reqVO.setName(name);
        return reqVO;
    }

    private static LmsCourseOutlineSortReqVO.Chapter buildSortChapter(Long id, List<Long> lessonIds) {
        LmsCourseOutlineSortReqVO.Chapter chapter = new LmsCourseOutlineSortReqVO.Chapter();
        chapter.setId(id);
        chapter.setLessonIds(lessonIds);
        return chapter;
    }

}
