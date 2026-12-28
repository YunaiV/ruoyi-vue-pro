package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsFavoriteMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.COURSE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsFavoriteServiceImpl} 的单元测试类
 *
 * @author HUIHUI
 */
@Import({LmsFavoriteServiceImpl.class, LmsCourseServiceImpl.class})
public class LmsFavoriteServiceImplTest extends BaseDbUnitTest {

    private static final Long STUDENT_ID = 100L;
    private static final Long OTHER_STUDENT_ID = 101L;

    @Resource
    private LmsFavoriteService favoriteService;
    @Resource
    private LmsCourseService courseService;

    @Resource
    private LmsFavoriteMapper favoriteMapper;
    @Resource
    private LmsCourseMapper courseMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsLecturerService lecturerService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsCourseChapterService courseChapterService;
    @MockitoBean
    private LmsCourseLessonService courseLessonService;
    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private LmsCourseQaService courseQaService;

    @Test
    public void testToggleFavorite_readd() {
        // mock 数据：他人的收藏不受影响
        Long courseId = createCourse().getId();
        favoriteService.toggleFavorite(OTHER_STUDENT_ID, courseId);

        // 调用，并断言：收藏
        assertTrue(favoriteService.toggleFavorite(STUDENT_ID, courseId));
        assertEquals(Collections.singleton(courseId), favoriteService.getFavoriteCourseIds(STUDENT_ID));

        // 调用，并断言：取消收藏
        assertFalse(favoriteService.toggleFavorite(STUDENT_ID, courseId));
        assertTrue(favoriteService.getFavoriteCourseIds(STUDENT_ID).isEmpty());

        // 调用，并断言：逻辑删除后，允许再次收藏
        assertTrue(favoriteService.toggleFavorite(STUDENT_ID, courseId));
        assertEquals(Collections.singleton(courseId), favoriteService.getFavoriteCourseIds(STUDENT_ID));
        assertEquals(Collections.singleton(courseId), favoriteService.getFavoriteCourseIds(OTHER_STUDENT_ID));
    }

    @Test
    public void testToggleFavorite_duplicate() {
        // mock 数据：并发收藏产生的重复行
        Long courseId = createCourse().getId();
        favoriteMapper.insert(new LmsFavoriteDO().setUserId(STUDENT_ID).setCourseId(courseId));
        favoriteMapper.insert(new LmsFavoriteDO().setUserId(STUDENT_ID).setCourseId(courseId));

        // 调用，并断言：查询时不报错，取消时一并删除
        assertNotNull(favoriteMapper.selectByUserIdAndCourseId(STUDENT_ID, courseId));
        assertFalse(favoriteService.toggleFavorite(STUDENT_ID, courseId));
        assertEquals(0, favoriteMapper.selectCount());
    }

    @Test
    public void testToggleFavorite_courseNotExists() {
        assertServiceException(() -> favoriteService.toggleFavorite(STUDENT_ID, 1024L), COURSE_NOT_EXISTS);
    }

    @Test
    public void testDeleteCourse_favorite() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus()));
        favoriteService.toggleFavorite(STUDENT_ID, course.getId());

        // 调用，并断言：删除课程时，一并删除收藏
        courseService.deleteCourse(course.getId());
        assertTrue(favoriteService.getFavoriteCourseIds(STUDENT_ID).isEmpty());
    }

    private LmsCourseDO createCourse() {
        return createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L));
        return course;
    }

}
