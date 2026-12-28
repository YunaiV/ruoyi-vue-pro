package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseCopyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.BaseLmsServiceTest;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LmsCourseServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsCourseServiceImplTest extends BaseLmsServiceTest {

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @Resource
    private LmsCategoryMapper categoryMapper;

    @Test
    public void testUpdateCourseStatus_transition() {
        LmsCourseDO course = createDraftCourse();
        createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 草稿不能直接下架
        assertServiceException(() -> courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.OFFLINE.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
        // 草稿、发布、下架、再发布
        courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.PUBLISHED.getStatus());
        assertNotNull(courseMapper.selectById(course.getId()).getPublishTime());
        assertServiceException(() -> courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.PUBLISHED.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
        courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.OFFLINE.getStatus());
        courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 不能退回草稿
        assertServiceException(() -> courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.DRAFT.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
    }

    @Test
    public void testUpdateCourseStatus_publishInvalid() {
        LmsCourseDO course = createDraftCourse();
        assertServiceException(() -> courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.PUBLISHED.getStatus()),
                COURSE_PUBLISH_NO_LESSON);

        // 音视频没有时长时，无法计算完课
        createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 0, 1);
        assertServiceException(() -> courseService.updateCourseStatus(course.getId(), LmsCourseStatusEnum.PUBLISHED.getStatus()),
                LESSON_DURATION_REQUIRED, "课时1");
    }

    @Test
    public void testDeleteCourse() {
        assertServiceException(() -> courseService.deleteCourse(createCourse().getId()), COURSE_DELETE_PUBLISHED);

        LmsCourseDO planned = createDraftCourse();
        createPlanCourse(createPlan(LmsPlanStatusEnum.DRAFT).getId(), planned.getId(), true, 0);
        assertServiceException(() -> courseService.deleteCourse(planned.getId()), COURSE_USED_BY_PLAN);

        LmsCourseDO enrolled = createDraftCourse();
        createEnrollment(STUDENT_ID, enrolled.getId(), 0L);
        assertServiceException(() -> courseService.deleteCourse(enrolled.getId()), COURSE_USED_BY_ENROLLMENT);

        LmsCourseDO unused = createDraftCourse();
        createLesson(unused.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        courseService.deleteCourse(unused.getId());
        assertNull(courseMapper.selectById(unused.getId()));
        assertTrue(lessonMapper.selectListByCourseId(unused.getId()).isEmpty());
    }

    @Test
    public void testCreateCourse_lecturerIds() {
        // mock 数据
        LmsCategoryDO category = createCategory();
        Long lecturerId = createLecturer(TEACHER_ID).getId();
        Long mainLecturerId = createLecturer(OTHER_TEACHER_ID).getId();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Arrays.asList(mainLecturerId, lecturerId));

        // 调用
        Long id = courseService.createCourse(reqVO);
        // 断言：保持传入顺序，首位为主讲
        assertEquals(Arrays.asList(mainLecturerId, lecturerId), courseMapper.selectById(id).getLecturerIds());
    }

    @Test
    public void testUpdateCourse_lecturerIds() {
        // mock 数据
        Long lecturerId = createLecturer(TEACHER_ID).getId();
        Long otherLecturerId = createLecturer(OTHER_TEACHER_ID).getId();
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(lecturerId, otherLecturerId)));
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(createCategory().getId(), Arrays.asList(otherLecturerId, lecturerId));
        reqVO.setId(course.getId());

        // 调用：交换主讲
        courseService.updateCourse(reqVO);
        // 断言：讲师顺序更新
        assertEquals(Arrays.asList(otherLecturerId, lecturerId), courseMapper.selectById(course.getId()).getLecturerIds());

        // 调用：清空讲师
        reqVO.setLecturerIds(Collections.emptyList());
        courseService.updateCourse(reqVO);
        // 断言：讲师被清空
        assertTrue(courseMapper.selectById(course.getId()).getLecturerIds().isEmpty());
    }

    @Test
    public void testUpdateCourse_disabled() {
        // mock 数据：课程已使用的分类、讲师被停用
        LmsCategoryDO category = createCategory();
        Long lecturerId = createLecturer(TEACHER_ID).getId();
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.singletonList(lecturerId));
        reqVO.setId(courseService.createCourse(reqVO));

        // 调用，并断言：讲师已停用
        lecturerMapper.updateById(new LmsLecturerDO().setId(lecturerId).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> courseService.updateCourse(reqVO), LECTURER_DISABLED, "讲师" + TEACHER_ID);
        // 调用，并断言：分类已停用
        categoryMapper.updateById(new LmsCategoryDO().setId(category.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        assertServiceException(() -> courseService.updateCourse(reqVO), CATEGORY_DISABLED, category.getName());
    }

    @Test
    public void testUpdateCourse_certTemplateNotExists() {
        // mock 数据
        LmsCourseDO course = createCourse();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(createCategory().getId(), Collections.emptyList());
        reqVO.setId(course.getId());
        reqVO.setCertificateTemplateId(1024L);

        // 调用，并断言：证书模板不存在
        assertServiceException(() -> courseService.updateCourse(reqVO), CERT_TEMPLATE_NOT_EXISTS);
        // 调用，并断言：证书模板存在
        reqVO.setCertificateTemplateId(createCertTemplate().getId());
        courseService.updateCourse(reqVO);
        assertEquals(reqVO.getCertificateTemplateId(), courseMapper.selectById(course.getId()).getCertificateTemplateId());
    }

    @Test
    public void testCopyCourse_lecturerIds() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(2L, 1L)));
        // 准备参数
        LmsCourseCopyReqVO reqVO = new LmsCourseCopyReqVO();
        reqVO.setId(course.getId());

        // 调用
        Long id = courseService.copyCourse(reqVO);
        // 断言
        assertEquals(Arrays.asList(2L, 1L), courseMapper.selectById(id).getLecturerIds());
    }

    @Test
    public void testCopyCourse_outline() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setPublishTime(LocalDateTime.now()));
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 2);
        // 准备参数
        LmsCourseCopyReqVO reqVO = new LmsCourseCopyReqVO();
        reqVO.setId(course.getId());

        // 调用
        Long id = courseService.copyCourse(reqVO);
        // 断言：新课程为草稿
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertNotEquals(course.getId(), id);
        assertEquals(course.getName() + "（副本）", newCourse.getName());
        assertEquals(LmsCourseStatusEnum.DRAFT.getStatus(), newCourse.getStatus());
        assertNull(newCourse.getPublishTime());
        assertEquals(2, newCourse.getLessonCount());
        // 断言：章节被复制
        List<LmsCourseChapterDO> newChapters = chapterMapper.selectListByCourseId(id);
        assertEquals(Arrays.asList("章节1", "章节2"), convertList(newChapters, LmsCourseChapterDO::getName));
        // 断言：课时被复制，且关联到新章节
        List<LmsCourseLessonDO> newLessons = courseLessonService.getLessonList(id);
        assertEquals(Arrays.asList(lesson1.getName(), lesson2.getName()), convertList(newLessons, LmsCourseLessonDO::getName));
        assertEquals(convertList(newChapters, LmsCourseChapterDO::getId), convertList(newLessons, LmsCourseLessonDO::getChapterId));
        assertEquals(60, newLessons.get(1).getDuration());
        // 断言：原课程的大纲不受影响
        assertEquals(Arrays.asList(lesson1.getId(), lesson2.getId()),
                convertList(courseLessonService.getLessonList(course.getId()), LmsCourseLessonDO::getId));
    }

    @Test
    public void testGetCoursePage_categoryId() {
        // mock 数据
        LmsCategoryDO category = createCategory();
        LmsCategoryDO child = new LmsCategoryDO().setParentId(category.getId()).setName("消防")
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(child);
        Long id = courseService.createCourse(buildSaveReqVO(child.getId(), Collections.emptyList()));
        courseService.createCourse(buildSaveReqVO(createCategory().getId(), Collections.emptyList())); // 分类不匹配
        // 准备参数
        LmsCoursePageReqVO reqVO = new LmsCoursePageReqVO();
        reqVO.setCategoryId(category.getId());

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCoursePage(reqVO);
        // 断言：包含子分类的课程
        assertEquals(1, pageResult.getTotal());
        assertEquals(id, pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetCoursePage_lecturerId() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(2L, 1L)));
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(11L))); // 讲师编号仅部分相同，不匹配
        createCourse(new LmsCourseDO().setName("消防演练").setLecturerIds(Collections.singletonList(1L))); // 名称不匹配
        createCourse(); // 没有讲师，不匹配
        // 准备参数
        LmsCoursePageReqVO reqVO = new LmsCoursePageReqVO();
        reqVO.setName("安全");
        reqVO.setLecturerId(1L);

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCoursePage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(course.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testJoinCourse() {
        // 未发布、关闭自主选课的课程不能加入
        assertServiceException(() -> enrollmentService.joinCourse(STUDENT_ID, createDraftCourse().getId()), PORTAL_COURSE_NOT_OPEN);
        LmsCourseDO disabled = createCourse(new LmsCourseDO().setDisableSelfLearning(true));
        assertServiceException(() -> enrollmentService.joinCourse(STUDENT_ID, disabled.getId()), PORTAL_COURSE_NOT_OPEN);

        // 不能重复加入；退课后再次加入时复用原记录
        LmsCourseDO course = createCourse();
        Long id = enrollmentService.joinCourse(STUDENT_ID, course.getId());
        assertServiceException(() -> enrollmentService.joinCourse(STUDENT_ID, course.getId()), ENROLLMENT_ALREADY_EXISTS);
        enrollmentService.withdrawEnrollment(ADMIN_ID, id);
        assertEquals(id, enrollmentService.joinCourse(STUDENT_ID, course.getId()));
    }

    private LmsCourseDO createDraftCourse() {
        return createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus()));
    }

    private LmsCategoryDO createCategory() {
        LmsCategoryDO category = new LmsCategoryDO().setParentId(LmsCategoryDO.PARENT_ID_ROOT).setName("安全")
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        return category;
    }

    private static LmsCourseSaveReqVO buildSaveReqVO(Long categoryId, List<Long> lecturerIds) {
        LmsCourseSaveReqVO reqVO = new LmsCourseSaveReqVO();
        reqVO.setName("安全生产");
        reqVO.setCategoryId(categoryId);
        reqVO.setDisableSelfLearning(false);
        reqVO.setSequential(false);
        reqVO.setAllowDrag(true);
        reqVO.setAllowSpeed(true);
        reqVO.setCredit(BigDecimal.ZERO);
        reqVO.setCertificateTemplateId(0L);
        reqVO.setCertificateValidDays(0);
        reqVO.setLecturerIds(lecturerIds);
        reqVO.setSort(0);
        return reqVO;
    }

}
