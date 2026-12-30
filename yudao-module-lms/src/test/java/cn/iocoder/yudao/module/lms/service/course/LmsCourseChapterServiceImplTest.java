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
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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
    private LmsCourseChapterServiceImpl courseChapterService;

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
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateChapter_success() {
        // mock 数据
        LmsCourseDO course = createCourse();

        // 调用
        Long firstId = courseChapterService.createChapter(buildSaveReqVO(course.getId(), "第一章"));
        Long secondId = courseChapterService.createChapter(buildSaveReqVO(course.getId(), "第二章"));
        // 断言：新章节排在最后
        List<LmsCourseChapterDO> chapters = chapterMapper.selectListByCourseId(course.getId());
        assertEquals(Arrays.asList(firstId, secondId), convertList(chapters, LmsCourseChapterDO::getId));
        assertEquals(Arrays.asList(0, 1), convertList(chapters, LmsCourseChapterDO::getSort));
    }

    @Test
    public void testCreateChapter_courseNotExists() {
        // 准备参数
        LmsCourseChapterSaveReqVO reqVO = buildSaveReqVO(-1L, "第一章");

        // 调用，并断言异常
        assertServiceException(() -> courseChapterService.createChapter(reqVO), COURSE_NOT_EXISTS);
        // 断言：没有新增章节
        assertEquals(0, chapterMapper.selectCount());
    }

    @Test
    public void testUpdateChapter_success() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long id = createChapter(course.getId(), 1).getId();
        // 准备参数
        LmsCourseChapterSaveReqVO reqVO = buildSaveReqVO(course.getId(), "新名称").setId(id);

        // 调用
        courseChapterService.updateChapter(reqVO);
        // 断言
        assertEquals("新名称", chapterMapper.selectById(id).getName());
    }

    @Test
    public void testUpdateChapter_courseMismatch() {
        // mock 数据：章节不属于该课程
        Long id = createChapter(createCourse().getId(), 1).getId();
        LmsCourseDO otherCourse = createCourse();
        // 准备参数
        LmsCourseChapterSaveReqVO reqVO = buildSaveReqVO(otherCourse.getId(), "新名称").setId(id);

        // 调用，并断言异常
        assertServiceException(() -> courseChapterService.updateChapter(reqVO), CHAPTER_COURSE_MISMATCH);
        // 断言：章节名称未变
        assertEquals("章节1", chapterMapper.selectById(id).getName());
    }

    @Test
    public void testDeleteChapter_success() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long id = createChapter(course.getId(), 1).getId();
        Long otherId = createChapter(course.getId(), 2).getId();

        // 调用
        courseChapterService.deleteChapter(id);
        // 断言：只删除指定的章节
        assertNull(chapterMapper.selectById(id));
        assertNotNull(chapterMapper.selectById(otherId));
    }

    @Test
    public void testDeleteChapter_notExists() {
        // mock 数据
        Long id = createChapter(createCourse().getId(), 1).getId();

        // 调用，并断言异常
        assertServiceException(() -> courseChapterService.deleteChapter(id + 1), CHAPTER_NOT_EXISTS);
        // 断言：已有章节未被删除
        assertNotNull(chapterMapper.selectById(id));
    }

    @Test
    public void testDeleteChapter_hasLesson() {
        // mock 数据
        LmsCourseLessonDO lesson = createLesson(createCourse().getId(), 1);

        // 调用，并断言异常
        assertServiceException(() -> courseChapterService.deleteChapter(lesson.getChapterId()), CHAPTER_HAS_LESSON);
        // 断言：章节未被删除
        assertNotNull(chapterMapper.selectById(lesson.getChapterId()));
    }

    @Test
    public void testUpdateOutlineSort_success() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), 2);
        // 准备参数：交换章节，并把课时都移动到第二章
        LmsCourseOutlineSortReqVO reqVO = new LmsCourseOutlineSortReqVO().setCourseId(course.getId())
                .setChapters(Arrays.asList(
                        buildSortChapter(lesson2.getChapterId(), Arrays.asList(lesson2.getId(), lesson1.getId())),
                        buildSortChapter(lesson1.getChapterId(), Collections.emptyList())));

        // 调用
        courseChapterService.updateOutlineSort(reqVO);
        // 断言：章节顺序更新
        List<LmsCourseChapterDO> chapters = chapterMapper.selectListByCourseId(course.getId());
        assertEquals(Arrays.asList(lesson2.getChapterId(), lesson1.getChapterId()),
                convertList(chapters, LmsCourseChapterDO::getId));
        // 断言：课时顺序与所属章节更新
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(course.getId());
        assertEquals(Arrays.asList(lesson2.getId(), lesson1.getId()), convertList(lessons, LmsCourseLessonDO::getId));
        assertEquals(lesson2.getChapterId(), lessons.get(1).getChapterId());
    }

    @Test
    public void testUpdateOutlineSort_outlineChanged() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), 2);
        // 准备参数：缺少第二章
        LmsCourseOutlineSortReqVO reqVO = new LmsCourseOutlineSortReqVO().setCourseId(course.getId())
                .setChapters(Collections.singletonList(
                        buildSortChapter(lesson1.getChapterId(), Arrays.asList(lesson1.getId(), lesson2.getId()))));

        // 调用，并断言异常
        assertServiceException(() -> courseChapterService.updateOutlineSort(reqVO), COURSE_OUTLINE_CHANGED);
        // 断言：课时的所属章节未变
        assertEquals(lesson2.getChapterId(), lessonMapper.selectById(lesson2.getId()).getChapterId());
    }

    private LmsCourseDO createCourse() {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private LmsCourseChapterDO createChapter(Long courseId, Integer sort) {
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        return chapter;
    }

    private LmsCourseLessonDO createLesson(Long courseId, Integer sort) {
        // 每个课时使用独立的章节，按章节顺序排列
        LmsCourseChapterDO chapter = createChapter(courseId, sort);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId())
                .setName("课时" + sort).setType(LmsLessonTypeEnum.ARTICLE.getType()).setContent("课时内容")
                .setDuration(0).setSort(sort);
        lessonMapper.insert(lesson);
        return lesson;
    }

    private static LmsCourseChapterSaveReqVO buildSaveReqVO(Long courseId, String name) {
        return new LmsCourseChapterSaveReqVO().setCourseId(courseId).setName(name);
    }

    private static LmsCourseOutlineSortReqVO.Chapter buildSortChapter(Long id, List<Long> lessonIds) {
        return new LmsCourseOutlineSortReqVO.Chapter().setId(id).setLessonIds(lessonIds);
    }

}
