package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.certificate.LmsCertificateTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseSortTypeEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageBO;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageExportRespBO;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsCourseServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsCourseServiceImpl.class, LmsCategoryServiceImpl.class, LmsCourseChapterServiceImpl.class,
        LmsCourseLessonServiceImpl.class, LmsLecturerServiceImpl.class, LmsCertificateTemplateServiceImpl.class,
        LmsPlanServiceImpl.class, LmsEnrollmentServiceImpl.class})
public class LmsCourseServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 讲师用户编号
     */
    private static final Long TEACHER_ID = 200L;
    /**
     * 另一讲师用户编号
     */
    private static final Long OTHER_TEACHER_ID = 201L;
    /**
     * 学员所在部门编号
     */
    private static final Long DEPT_ID = 101L;
    /**
     * 学员所在部门的上级部门编号
     */
    private static final Long PARENT_DEPT_ID = 100L;
    /**
     * 其他部门编号
     */
    private static final Long OTHER_DEPT_ID = 200L;

    @Resource
    private LmsCourseServiceImpl courseService;

    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCategoryMapper categoryMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;
    @Resource
    private LmsLecturerMapper lecturerMapper;
    @Resource
    private LmsCertificateTemplateMapper certificateTemplateMapper;
    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private LmsCreditRecordService creditRecordService;
    @MockitoBean
    private LmsFavoriteService favoriteService;
    @MockitoBean
    private LmsCourseQaService courseQaService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testUpdateCourseStatus_success() {
        // mock 数据
        Long id = createDraftCourse().getId();
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用：草稿发布
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：记录发布时间
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), course.getStatus());
        assertNotNull(course.getPublishTime());

        // 调用：下架
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.OFFLINE.getStatus());
        // 断言：状态为已下架
        assertEquals(LmsCourseStatusEnum.OFFLINE.getStatus(), courseMapper.selectById(id).getStatus());

        // 调用：再次发布
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：状态为已发布
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), courseMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateCourseStatus_draftToOffline() {
        // mock 数据
        Long id = createDraftCourse().getId();

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.OFFLINE.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
        // 断言：状态未变
        assertEquals(LmsCourseStatusEnum.DRAFT.getStatus(), courseMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateCourseStatus_published() {
        // mock 数据
        Long id = createCourse().getId();

        // 调用，并断言异常：不能重复发布，也不能退回草稿
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.DRAFT.getStatus()),
                COURSE_STATUS_TRANSITION_INVALID);
        // 断言：状态未变
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), courseMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateCourseStatus_noLesson() {
        // mock 数据
        Long id = createDraftCourse().getId();

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus()),
                COURSE_PUBLISH_NO_LESSON);
        // 断言：课程仍为草稿
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(LmsCourseStatusEnum.DRAFT.getStatus(), course.getStatus());
        assertNull(course.getPublishTime());
    }

    @Test
    public void testUpdateCourseStatus_noDuration() {
        // mock 数据：音视频没有时长时，无法计算完课
        Long id = createDraftCourse().getId();
        createLesson(id, LmsLessonTypeEnum.VIDEO, 0, 1);

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus()),
                LESSON_DURATION_REQUIRED, "课时1");
        // 断言：课程仍为草稿
        assertEquals(LmsCourseStatusEnum.DRAFT.getStatus(), courseMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateCourseStatus_draftLesson() {
        // mock 数据：只有草稿课时
        Long id = createDraftCourse().getId();
        LmsCourseLessonDO draft = createLesson(id, LmsLessonTypeEnum.VIDEO, 0, 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPublished(false));

        // 调用，并断言异常：草稿课时不算作课时，也不校验时长
        assertServiceException(() -> courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus()),
                COURSE_PUBLISH_NO_LESSON);

        // mock 数据：新增已发布课时
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 2);

        // 调用
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：草稿音视频课时未填时长，不影响课程发布
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), courseMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateCourseStatus_scheduled() {
        // mock 数据：草稿课程设置了未来的上架时间
        LocalDateTime publishTime = LocalDateTime.now().plusDays(1).withNano(0);
        Long id = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus())
                .setPublishTime(publishTime)).getId();
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 1);
        // mock 方法
        mockStudentDept();

        // 调用：发布
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：保留未来的上架时间，即定时上架
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), course.getStatus());
        assertEquals(publishTime, course.getPublishTime());
        // 断言：未到上架时间，课程中心不可见，也不可访问
        assertEquals(0, courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID).getTotal());
        assertServiceException(() -> courseService.validateCatalogCourse(id, STUDENT_ID), PORTAL_COURSE_NOT_OPEN);
        assertFalse(courseService.isCourseUpcoming(course));

        // mock 数据：到达上架时间
        courseMapper.updateById(new LmsCourseDO().setId(id).setPublishTime(LocalDateTime.now().minusMinutes(1)));

        // 调用，并断言：课程中心可见，且可访问
        assertEquals(1, courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID).getTotal());
        assertEquals(id, courseService.validateCatalogCourse(id, STUDENT_ID).getId());
    }

    @Test
    public void testUpdateCourseStatus_upcoming() {
        // mock 数据：草稿课程开启即将上线预告，未设置上架时间
        Long id = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus())
                .setUpcoming(true)).getId();
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用：发布
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：上架时间保持为空，课程处于预告中
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), course.getStatus());
        assertNull(course.getPublishTime());
        assertTrue(courseService.isCourseUpcoming(course));
    }

    @Test
    public void testUpdateCourseStatus_republish() {
        // mock 数据：已下架课程的上架时间已生效
        LocalDateTime oldPublishTime = LocalDateTime.now().minusDays(1).withNano(0);
        Long id = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.OFFLINE.getStatus())
                .setPublishTime(oldPublishTime)).getId();
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用：再次发布
        courseService.updateCourseStatus(id, LmsCourseStatusEnum.PUBLISHED.getStatus());
        // 断言：立即上架，上架时间更新为当前时间
        assertTrue(courseMapper.selectById(id).getPublishTime().isAfter(oldPublishTime));
    }

    @Test
    public void testDeleteCourse_success() {
        // mock 数据
        Long id = createDraftCourse().getId();
        createLesson(id, LmsLessonTypeEnum.ARTICLE, 0, 1);
        Long otherId = createDraftCourse().getId();
        createLesson(otherId, LmsLessonTypeEnum.ARTICLE, 0, 1);

        // 调用
        courseService.deleteCourse(id);
        // 断言：课程、大纲与收藏被删除
        assertNull(courseMapper.selectById(id));
        assertTrue(chapterMapper.selectListByCourseId(id).isEmpty());
        assertTrue(lessonMapper.selectListByCourseId(id).isEmpty());
        verify(favoriteService).deleteFavoriteListByCourseId(eq(id));
        // 断言：其他课程不受影响
        assertNotNull(courseMapper.selectById(otherId));
        assertEquals(1, chapterMapper.selectListByCourseId(otherId).size());
        assertEquals(1, lessonMapper.selectListByCourseId(otherId).size());
    }

    @Test
    public void testDeleteCourse_published() {
        // mock 数据
        Long id = createCourse().getId();

        // 调用，并断言异常
        assertServiceException(() -> courseService.deleteCourse(id), COURSE_DELETE_PUBLISHED);
        // 断言：课程未被删除
        assertNotNull(courseMapper.selectById(id));
    }

    @Test
    public void testDeleteCourse_usedByPlan() {
        // mock 数据
        Long id = createDraftCourse().getId();
        createPlanCourse(createPlan(LmsPlanStatusEnum.DRAFT).getId(), id, true, 0);

        // 调用，并断言异常
        assertServiceException(() -> courseService.deleteCourse(id), COURSE_USED_BY_PLAN);
        // 断言：课程未被删除
        assertNotNull(courseMapper.selectById(id));
    }

    @Test
    public void testDeleteCourse_usedByEnrollment() {
        // mock 数据
        Long id = createDraftCourse().getId();
        createEnrollment(STUDENT_ID, id, LmsEnrollmentDO.PLAN_ID_NONE);

        // 调用，并断言异常
        assertServiceException(() -> courseService.deleteCourse(id), COURSE_USED_BY_ENROLLMENT);
        // 断言：课程未被删除
        assertNotNull(courseMapper.selectById(id));
    }

    @Test
    public void testDeleteCourse_usedBySchedule() {
        // mock 数据
        Long id = createDraftCourse().getId();
        // mock 方法
        when(planScheduleService.getScheduleCountByCourseId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> courseService.deleteCourse(id), COURSE_USED_BY_SCHEDULE);
        // 断言：课程未被删除
        assertNotNull(courseMapper.selectById(id));
    }

    @Test
    public void testDeleteCourse_usedByQa() {
        // mock 数据
        Long id = createDraftCourse().getId();
        // mock 方法
        when(courseQaService.getCourseQaCountByCourseId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> courseService.deleteCourse(id), COURSE_USED_BY_QA);
        // 断言：课程未被删除
        assertNotNull(courseMapper.selectById(id));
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
    public void testCreateCourse_attachments() {
        // mock 数据
        LmsCategoryDO category = createCategory();
        // 准备参数
        LmsFileSaveReqVO file = new LmsFileSaveReqVO().setName("a.pdf").setExtension("pdf")
                .setFileSize(2048L).setUrl("http://files.test/20261226/a.pdf");
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.emptyList())
                .setAttachments(Collections.singletonList(file));

        // 调用
        Long id = courseService.createCourse(reqVO);
        // 断言：直接保存前端传递的附件信息
        List<LmsCourseDO.Attachment> attachments = courseMapper.selectById(id).getAttachments();
        assertEquals(1, attachments.size());
        assertPojoEquals(file, attachments.get(0));
    }

    @Test
    public void testCreateCourse_categoryIdsAndDeptIds() {
        // mock 数据
        Long categoryId = createCategory().getId();
        Long otherCategoryId = createCategory().getId();
        // 准备参数：分类与部门都有重复
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(categoryId, Collections.emptyList())
                .setCategoryIds(Arrays.asList(otherCategoryId, categoryId, otherCategoryId))
                .setDeptIds(Arrays.asList(PARENT_DEPT_ID, OTHER_DEPT_ID, PARENT_DEPT_ID));

        // 调用
        Long id = courseService.createCourse(reqVO);
        // 断言：去重并保持传入顺序
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(Arrays.asList(otherCategoryId, categoryId), course.getCategoryIds());
        assertEquals(Arrays.asList(PARENT_DEPT_ID, OTHER_DEPT_ID), course.getDeptIds());
        // 断言：校验了可见部门
        verify(deptApi).validateDeptList(eq(reqVO.getDeptIds()));
    }

    @Test
    public void testCreateCourse_categoryNotExists() {
        // 准备参数
        Long categoryId = createCategory().getId();
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(categoryId, Collections.emptyList())
                .setCategoryIds(Arrays.asList(categoryId, 1024L));

        // 调用，并断言异常
        assertServiceException(() -> courseService.createCourse(reqVO), CATEGORY_NOT_EXISTS);
    }

    @Test
    public void testUpdateCourse_categoryIds() {
        // mock 数据
        LmsCourseDO course = createCourse();
        Long categoryId = createCategory().getId();
        Long otherCategoryId = createCategory().getId();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(categoryId, Collections.emptyList()).setId(course.getId())
                .setCategoryIds(Arrays.asList(categoryId, otherCategoryId, categoryId));

        // 调用
        courseService.updateCourse(reqVO);
        // 断言：分类去重更新
        assertEquals(Arrays.asList(categoryId, otherCategoryId), courseMapper.selectById(course.getId()).getCategoryIds());
    }

    @Test
    public void testUpdateCourse_clearDeptIds() {
        // mock 数据：课程仅其他部门可见
        LmsCourseDO course = createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(OTHER_DEPT_ID)));
        LmsCategoryDO category = createCategory();
        // mock 方法
        mockStudentDept();

        // 调用，并断言异常：学员不可见
        assertServiceException(() -> courseService.validateCatalogCourse(course.getId(), STUDENT_ID),
                PORTAL_COURSE_OUT_OF_SCOPE);

        // 调用：编辑时清空可见部门
        courseService.updateCourse(buildSaveReqVO(category.getId(), Collections.emptyList()).setId(course.getId()));
        // 断言：恢复全员可见
        assertTrue(courseMapper.selectById(course.getId()).getDeptIds().isEmpty());
        assertEquals(course.getId(), courseService.validateCatalogCourse(course.getId(), STUDENT_ID).getId());
        assertEquals(1, courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID).getTotal());
    }

    @Test
    public void testUpdateCourse_lecturerIds() {
        // mock 数据
        Long lecturerId = createLecturer(TEACHER_ID).getId();
        Long otherLecturerId = createLecturer(OTHER_TEACHER_ID).getId();
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(lecturerId, otherLecturerId)));
        LmsCategoryDO category = createCategory();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Arrays.asList(otherLecturerId, lecturerId))
                .setId(course.getId());

        // 调用：交换主讲
        courseService.updateCourse(reqVO);
        // 断言：讲师顺序更新
        assertEquals(Arrays.asList(otherLecturerId, lecturerId), courseMapper.selectById(course.getId()).getLecturerIds());

        // 调用：清空讲师
        courseService.updateCourse(reqVO.setLecturerIds(Collections.emptyList()));
        // 断言：讲师被清空
        assertTrue(courseMapper.selectById(course.getId()).getLecturerIds().isEmpty());
    }

    @Test
    public void testUpdateCourse_clear() {
        // mock 数据：课程已填写全部选填字段
        LmsCategoryDO category = createCategory();
        Long lecturerId = createLecturer(TEACHER_ID).getId();
        LmsCourseDO.Attachment attachment = new LmsCourseDO.Attachment().setName("a.pdf").setExtension("pdf")
                .setFileSize(2048L).setUrl("http://files.test/20261226/a.pdf");
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(lecturerId))
                .setDeptIds(Collections.singletonList(OTHER_DEPT_ID))
                .setAttachments(Collections.singletonList(attachment)).setCoverUrl("http://files.test/20261226/cover.png")
                .setIntroduction("课程简介").setDescription("课程详情"));
        // 准备参数：选填字段都为空
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), null).setId(course.getId());

        // 调用
        courseService.updateCourse(reqVO);
        // 断言：选填字段都被清空
        LmsCourseDO dbCourse = courseMapper.selectById(course.getId());
        assertEquals("", dbCourse.getCoverUrl());
        assertEquals("", dbCourse.getIntroduction());
        assertEquals("", dbCourse.getDescription());
        assertTrue(dbCourse.getLecturerIds().isEmpty());
        assertTrue(dbCourse.getDeptIds().isEmpty());
        assertTrue(dbCourse.getAttachments().isEmpty());
        // 断言：课程状态不受影响
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), dbCourse.getStatus());
    }

    @Test
    public void testUpdateCourse_lecturerDisabled() {
        // mock 数据：课程已使用的讲师被停用
        LmsCategoryDO category = createCategory();
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(lecturer.getId())));
        lecturerMapper.updateById(new LmsLecturerDO().setId(lecturer.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.singletonList(lecturer.getId()))
                .setId(course.getId()).setName("新名称");

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourse(reqVO), LECTURER_DISABLED, lecturer.getName());
        // 断言：课程未变
        assertEquals("安全生产", courseMapper.selectById(course.getId()).getName());
    }

    @Test
    public void testUpdateCourse_categoryDisabled() {
        // mock 数据：分类被停用
        LmsCategoryDO category = createCategory();
        LmsCourseDO course = createCourse();
        categoryMapper.updateById(new LmsCategoryDO().setId(category.getId()).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.emptyList())
                .setId(course.getId()).setName("新名称");

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourse(reqVO), CATEGORY_DISABLED, category.getName());
        // 断言：课程未变
        assertEquals("安全生产", courseMapper.selectById(course.getId()).getName());
    }

    @Test
    public void testUpdateCourse_certificateTemplate() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCertificateTemplateDO template = createCertificateTemplate();
        LmsCategoryDO category = createCategory();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.emptyList())
                .setId(course.getId()).setCertificateTemplateId(template.getId());

        // 调用
        courseService.updateCourse(reqVO);
        // 断言
        assertEquals(template.getId(), courseMapper.selectById(course.getId()).getCertificateTemplateId());
    }

    @Test
    public void testUpdateCourse_certificateTemplateNotExists() {
        // mock 数据
        LmsCourseDO course = createCourse();
        LmsCategoryDO category = createCategory();
        // 准备参数
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(category.getId(), Collections.emptyList())
                .setId(course.getId()).setName("新名称").setCertificateTemplateId(1024L);

        // 调用，并断言异常
        assertServiceException(() -> courseService.updateCourse(reqVO), CERTIFICATE_TEMPLATE_NOT_EXISTS);
        // 断言：课程未变
        assertEquals("安全生产", courseMapper.selectById(course.getId()).getName());
    }

    @Test
    public void testCreateCourse_operationFields() {
        // 准备参数：设置未来的上架时间，未填写是否预告
        LocalDateTime publishTime = LocalDateTime.now().plusDays(1).withNano(0);
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(createCategory().getId(), Collections.emptyList())
                .setPublishTime(publishTime);

        // 调用
        Long id = courseService.createCourse(reqVO);
        // 断言：保存上架时间，预告默认关闭，统计数初始为 0
        LmsCourseDO course = courseMapper.selectById(id);
        assertEquals(publishTime, course.getPublishTime());
        assertFalse(course.getUpcoming());
        assertEquals(0, course.getTotalDuration());
        assertEquals(0, course.getStudentCount());
    }

    @Test
    public void testUpdateCourse_publishedPublishTime() {
        // mock 数据：已发布课程的上架时间已生效
        LocalDateTime oldPublishTime = LocalDateTime.now().minusDays(1).withNano(0);
        LmsCourseDO course = createCourse(new LmsCourseDO().setPublishTime(oldPublishTime));
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(createCategory().getId(), Collections.emptyList()).setId(course.getId());

        // 调用：未填上架时间
        courseService.updateCourse(reqVO);
        // 断言：保留已生效的上架时间
        assertEquals(oldPublishTime, courseMapper.selectById(course.getId()).getPublishTime());

        // 调用：开启预告，未填上架时间
        courseService.updateCourse(reqVO.setUpcoming(true));
        // 断言：上架时间被清空，课程处于预告中
        LmsCourseDO upcomingCourse = courseMapper.selectById(course.getId());
        assertNull(upcomingCourse.getPublishTime());
        assertTrue(courseService.isCourseUpcoming(upcomingCourse));

        // 调用：关闭预告，未填上架时间
        courseService.updateCourse(reqVO.setUpcoming(false));
        // 断言：立即上架
        LmsCourseDO dbCourse = courseMapper.selectById(course.getId());
        assertNotNull(dbCourse.getPublishTime());
        assertFalse(dbCourse.getPublishTime().isAfter(LocalDateTime.now()));

        // 调用：填写未来的上架时间
        LocalDateTime publishTime = LocalDateTime.now().plusDays(1).withNano(0);
        courseService.updateCourse(reqVO.setPublishTime(publishTime));
        // 断言：保存为定时上架
        assertEquals(publishTime, courseMapper.selectById(course.getId()).getPublishTime());
    }

    @Test
    public void testUpdateCourse_draftPublishTime() {
        // mock 数据：草稿课程已设置上架时间
        LmsCourseDO course = createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus())
                .setPublishTime(LocalDateTime.now().plusDays(1)));
        LmsCourseSaveReqVO reqVO = buildSaveReqVO(createCategory().getId(), Collections.emptyList()).setId(course.getId());

        // 调用：清空上架时间
        courseService.updateCourse(reqVO);
        // 断言：上架时间被清空
        assertNull(courseMapper.selectById(course.getId()).getPublishTime());
    }

    @Test
    public void testCopyCourse_lecturerIds() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(2L, 1L)));

        // 调用
        Long id = courseService.copyCourse(course.getId());
        // 断言
        assertEquals(Arrays.asList(2L, 1L), courseMapper.selectById(id).getLecturerIds());
    }

    @Test
    public void testCopyCourse_categoryIdsAndDeptIds() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setCategoryIds(Arrays.asList(2L, 1L))
                .setDeptIds(Arrays.asList(PARENT_DEPT_ID, OTHER_DEPT_ID)));

        // 调用
        Long id = courseService.copyCourse(course.getId());
        // 断言：完整保留分类与可见部门
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertEquals(Arrays.asList(2L, 1L), newCourse.getCategoryIds());
        assertEquals(Arrays.asList(PARENT_DEPT_ID, OTHER_DEPT_ID), newCourse.getDeptIds());
    }

    @Test
    public void testCopyCourse_outline() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setPublishTime(LocalDateTime.now()));
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 2);

        // 调用
        Long id = courseService.copyCourse(course.getId());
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
        List<LmsCourseLessonDO> newLessons = lessonMapper.selectListByCourseId(id);
        assertEquals(Arrays.asList(lesson1.getName(), lesson2.getName()), convertList(newLessons, LmsCourseLessonDO::getName));
        assertEquals(convertList(newChapters, LmsCourseChapterDO::getId), convertList(newLessons, LmsCourseLessonDO::getChapterId));
        assertEquals(60, newLessons.get(1).getDuration());
        // 断言：原课程的大纲不受影响
        List<LmsCourseLessonDO> oldLessons = lessonMapper.selectListByCourseId(course.getId());
        assertEquals(Arrays.asList(lesson1.getId(), lesson2.getId()), convertList(oldLessons, LmsCourseLessonDO::getId));
    }

    @Test
    public void testCopyCourse_draftLesson() {
        // mock 数据：已发布且开启试看的课时、草稿课时
        LmsCourseDO course = createCourse();
        LmsCourseLessonDO lesson1 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(lesson1.getId()).setPreview(true));
        LmsCourseLessonDO lesson2 = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 0, 2);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(lesson2.getId()).setPublished(false));

        // 调用
        Long id = courseService.copyCourse(course.getId());
        // 断言：复制全部课时，课时数只统计已发布课时
        assertEquals(1, courseMapper.selectById(id).getLessonCount());
        List<LmsCourseLessonDO> newLessons = lessonMapper.selectListByCourseId(id);
        assertEquals(2, newLessons.size());
        // 断言：保留发布状态与试看设置
        assertTrue(newLessons.get(0).getPublished());
        assertTrue(newLessons.get(0).getPreview());
        assertFalse(newLessons.get(1).getPublished());
        assertFalse(newLessons.get(1).getPreview());
    }

    @Test
    public void testCopyCourse_operationFields() {
        // mock 数据：预告中的课程，已有学习人次
        LmsCourseDO course = createCourse(new LmsCourseDO().setUpcoming(true)
                .setPublishTime(LocalDateTime.now().plusDays(1)).setTotalDuration(999).setStudentCount(8));
        createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        createLesson(course.getId(), LmsLessonTypeEnum.AUDIO, 30, 2);
        createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 50, 3); // 非音视频，不计入
        LmsCourseLessonDO draft = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 100, 4); // 草稿，不计入
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPublished(false));

        // 调用
        Long id = courseService.copyCourse(course.getId());
        // 断言：总时长只统计已发布的音视频课时，学习人次、预告与上架时间被重置
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertEquals(90, newCourse.getTotalDuration());
        assertEquals(0, newCourse.getStudentCount());
        assertFalse(newCourse.getUpcoming());
        assertNull(newCourse.getPublishTime());
    }

    @Test
    public void testGetCoursePage_categoryId() {
        // mock 数据
        LmsCategoryDO category = createCategory();
        LmsCategoryDO child = new LmsCategoryDO().setParentId(category.getId()).setName("消防")
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(child);
        LmsCategoryDO other = createCategory();
        Long id = courseService.createCourse(buildSaveReqVO(other.getId(), Collections.emptyList())
                .setCategoryIds(Arrays.asList(other.getId(), child.getId()))); // 多分类，其中之一为子分类
        courseService.createCourse(buildSaveReqVO(other.getId(), Collections.emptyList())); // 分类不匹配
        // 准备参数
        LmsCoursePageReqVO reqVO = new LmsCoursePageReqVO().setCategoryId(category.getId());

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCoursePage(reqVO);
        // 断言：按父分类检索，包含子分类的多分类课程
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
        LmsCoursePageReqVO reqVO = new LmsCoursePageReqVO().setName("安全").setLecturerId(1L);

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCoursePage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(course.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetCatalogCoursePage_lecturerId() {
        // mock 数据
        LmsCourseDO course = createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(2L, 1L)));
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(11L))); // 讲师编号仅部分相同，不匹配
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(1L))
                .setDisableSelfLearning(true)); // 禁止自主选课，不匹配
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus())); // 未发布，不匹配
        // mock 方法
        mockStudentDept();
        // 准备参数
        LmsPortalCoursePageReqVO reqVO = new LmsPortalCoursePageReqVO().setLecturerId(1L);

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(reqVO, STUDENT_ID);
        // 断言：只返回该讲师参与的开放课程
        assertEquals(1, pageResult.getTotal());
        assertEquals(course.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetCatalogCoursePage_deptIds() {
        // mock 数据
        LmsCourseDO allCourse = createCourse(); // 全员可见
        LmsCourseDO parentCourse = createCourse(new LmsCourseDO()
                .setDeptIds(Collections.singletonList(PARENT_DEPT_ID))); // 指定上级部门，子部门学员可见
        createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(OTHER_DEPT_ID))); // 指定其他部门，不可见
        createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(1010L))); // 部门编号仅部分相同，不可见
        // mock 方法
        mockStudentDept();

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID);
        // 断言：只返回全员可见与学员部门可见的课程
        assertEquals(2, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(allCourse.getId(), parentCourse.getId())),
                convertSet(pageResult.getList(), LmsCourseDO::getId));
    }

    @Test
    public void testGetCatalogCoursePage_userWithoutDept() {
        // mock 数据
        LmsCourseDO allCourse = createCourse(); // 全员可见
        createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(PARENT_DEPT_ID))); // 指定部门，不可见
        // mock 方法：学员没有部门
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID));

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID);
        // 断言：只返回全员可见的课程
        assertEquals(1, pageResult.getTotal());
        assertEquals(allCourse.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testValidateCatalogCourse_deptIds() {
        // mock 数据
        LmsCourseDO allCourse = createCourse();
        LmsCourseDO parentCourse = createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(PARENT_DEPT_ID)));
        LmsCourseDO otherCourse = createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(OTHER_DEPT_ID)));
        // mock 方法
        mockStudentDept();

        // 调用，并断言：全员可见、指定上级部门的课程均可访问
        assertEquals(allCourse.getId(), courseService.validateCatalogCourse(allCourse.getId(), STUDENT_ID).getId());
        assertEquals(parentCourse.getId(), courseService.validateCatalogCourse(parentCourse.getId(), STUDENT_ID).getId());

        // 调用，并断言异常：不在可见部门范围内
        assertServiceException(() -> courseService.validateCatalogCourse(otherCourse.getId(), STUDENT_ID),
                PORTAL_COURSE_OUT_OF_SCOPE);
    }

    @Test
    public void testValidateCatalogCourse_notOpen() {
        // mock 数据：禁止自主选课
        LmsCourseDO course = createCourse(new LmsCourseDO().setDisableSelfLearning(true));

        // 调用，并断言异常
        assertServiceException(() -> courseService.validateCatalogCourse(course.getId(), STUDENT_ID),
                PORTAL_COURSE_NOT_OPEN);
    }

    @Test
    public void testGetCatalogCoursePage_upcoming() {
        // mock 数据
        LmsCourseDO futureUpcoming = createCourse(new LmsCourseDO().setUpcoming(true)
                .setPublishTime(LocalDateTime.now().plusDays(1))); // 预告且未到上架时间，可见
        LmsCourseDO nullUpcoming = createCourse(new LmsCourseDO().setUpcoming(true)); // 预告且未设置上架时间，可见
        LmsCourseDO pastUpcoming = createCourse(new LmsCourseDO().setUpcoming(true)
                .setPublishTime(LocalDateTime.now().minusDays(1))); // 预告但已到上架时间，可见
        createCourse(new LmsCourseDO().setPublishTime(LocalDateTime.now().plusDays(1))); // 定时上架未到时间，不可见
        // mock 方法
        mockStudentDept();

        // 调用
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID);
        // 断言：预告课程提前可见
        assertEquals(3, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(futureUpcoming.getId(), nullUpcoming.getId(), pastUpcoming.getId())),
                convertSet(pageResult.getList(), LmsCourseDO::getId));

        // 调用，并断言：未到上架时间的预告课程处于预告中，已到上架时间则不再预告
        assertTrue(courseService.isCourseUpcoming(courseMapper.selectById(futureUpcoming.getId())));
        assertTrue(courseService.isCourseUpcoming(courseMapper.selectById(nullUpcoming.getId())));
        assertFalse(courseService.isCourseUpcoming(courseMapper.selectById(pastUpcoming.getId())));

        // 调用，并断言：预告课程仍可访问详情
        assertEquals(futureUpcoming.getId(), courseService.validateCatalogCourse(futureUpcoming.getId(), STUDENT_ID).getId());
    }

    @Test
    public void testGetCatalogCoursePage_sortType() {
        // mock 数据
        LocalDateTime now = LocalDateTime.now();
        LmsCourseDO course1 = createCourse(new LmsCourseDO().setSort(2).setStudentCount(5).setPublishTime(now.minusDays(1)));
        LmsCourseDO course2 = createCourse(new LmsCourseDO().setSort(1).setStudentCount(10).setPublishTime(now.minusDays(3)));
        LmsCourseDO course3 = createCourse(new LmsCourseDO().setSort(0).setStudentCount(5).setPublishTime(now.minusDays(2)));
        // mock 方法
        mockStudentDept();

        // 调用：热门排序
        PageResult<LmsCourseDO> hotResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO()
                .setSortType(LmsCourseSortTypeEnum.HOT.getType()), STUDENT_ID);
        // 断言：学习人次倒序，相同时按显示顺序
        assertEquals(Arrays.asList(course2.getId(), course3.getId(), course1.getId()),
                convertList(hotResult.getList(), LmsCourseDO::getId));

        // 调用：最新上线
        PageResult<LmsCourseDO> latestResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO()
                .setSortType(LmsCourseSortTypeEnum.LATEST.getType()), STUDENT_ID);
        // 断言：上架时间倒序
        assertEquals(Arrays.asList(course1.getId(), course3.getId(), course2.getId()),
                convertList(latestResult.getList(), LmsCourseDO::getId));

        // 调用：默认排序
        PageResult<LmsCourseDO> defaultResult = courseService.getCatalogCoursePage(new LmsPortalCoursePageReqVO(), STUDENT_ID);
        // 断言：显示顺序正序
        assertEquals(Arrays.asList(course3.getId(), course2.getId(), course1.getId()),
                convertList(defaultResult.getList(), LmsCourseDO::getId));
    }

    @Test
    public void testGetCourseCountByCategoryId() {
        // mock 数据
        createCourse(new LmsCourseDO().setCategoryIds(Arrays.asList(1L, 2L)));
        createCourse(new LmsCourseDO().setCategoryIds(Collections.singletonList(11L))); // 分类编号仅部分相同

        // 调用，并断言：多分类课程在每个分类下都计数
        assertEquals(1L, courseService.getCourseCountByCategoryId(1L));
        assertEquals(1L, courseService.getCourseCountByCategoryId(2L));
        assertEquals(0L, courseService.getCourseCountByCategoryId(3L));
    }

    @Test
    public void testExportAndImportCoursePackage() {
        // mock 数据：带分类、讲师、证书模板、附件的已发布课程，含已发布与草稿课时
        LmsCategoryDO category = createCategory();
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LmsCertificateTemplateDO template = createCertificateTemplate();
        LmsCourseDO course = createCourse(new LmsCourseDO().setName("安全/生产\n培训").setCategoryIds(Collections.singletonList(category.getId()))
                .setLecturerIds(Collections.singletonList(lecturer.getId())).setCertificateTemplateId(template.getId())
                .setIntroduction("全员必修").setCredit(new BigDecimal("1.50")).setAllowDrag(false).setSort(3)
                .setPublishTime(LocalDateTime.now()).setStudentCount(8)
                .setAttachments(Collections.singletonList(new LmsCourseDO.Attachment().setName("手册.pdf").setFileSize(1024L)
                        .setExtension("pdf").setUrl("https://www.iocoder.cn/a.pdf"))));
        LmsCourseLessonDO video = createLesson(course.getId(), LmsLessonTypeEnum.VIDEO, 60, 1);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(video.getId()).setUrl("https://www.iocoder.cn/a.mp4")
                .setInstructorNotes("讲师备注").setPreview(true));
        LmsCourseLessonDO article = createLesson(course.getId(), LmsLessonTypeEnum.ARTICLE, 30, 2);
        LmsCourseLessonDO draft = createLesson(course.getId(), LmsLessonTypeEnum.AUDIO, 100, 3);
        lessonMapper.updateById(new LmsCourseLessonDO().setId(draft.getId()).setPublished(false));

        // 调用：导出
        LmsCoursePackageExportRespBO respBO = courseService.exportCoursePackage(course.getId());
        // 断言：文件名去除换行与路径分隔符
        assertEquals("安全生产培训.zip", respBO.getFileName());

        // 调用：导入
        Long id = courseService.importCoursePackage(new ByteArrayInputStream(respBO.getContent()));
        // 断言：新课程为草稿，保留课程字段与附件，重置运营字段
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertNotEquals(course.getId(), id);
        assertEquals("安全/生产\n培训", newCourse.getName());
        assertEquals(LmsCourseStatusEnum.DRAFT.getStatus(), newCourse.getStatus());
        assertNull(newCourse.getPublishTime());
        assertFalse(newCourse.getUpcoming());
        assertEquals(0, newCourse.getStudentCount());
        assertEquals(Collections.singletonList(category.getId()), newCourse.getCategoryIds());
        assertEquals(Collections.singletonList(lecturer.getId()), newCourse.getLecturerIds());
        assertEquals(template.getId(), newCourse.getCertificateTemplateId());
        assertEquals("全员必修", newCourse.getIntroduction());
        assertEquals(0, new BigDecimal("1.50").compareTo(newCourse.getCredit()));
        assertFalse(newCourse.getAllowDrag());
        assertTrue(newCourse.getAllowSpeed());
        assertEquals(3, newCourse.getSort());
        assertEquals(1, newCourse.getAttachments().size());
        assertEquals("手册.pdf", newCourse.getAttachments().get(0).getName());
        assertEquals("https://www.iocoder.cn/a.pdf", newCourse.getAttachments().get(0).getUrl());
        // 断言：课时数、总时长只统计已发布课时
        assertEquals(2, newCourse.getLessonCount());
        assertEquals(60, newCourse.getTotalDuration());
        // 断言：章节与课时被重建，且关联到新章节
        List<LmsCourseChapterDO> newChapters = chapterMapper.selectListByCourseId(id);
        assertEquals(Arrays.asList("章节1", "章节2", "章节3"), convertList(newChapters, LmsCourseChapterDO::getName));
        List<LmsCourseLessonDO> newLessons = lessonMapper.selectListByCourseId(id);
        assertEquals(Arrays.asList(video.getName(), article.getName(), draft.getName()),
                convertList(newLessons, LmsCourseLessonDO::getName));
        assertEquals(convertList(newChapters, LmsCourseChapterDO::getId), convertList(newLessons, LmsCourseLessonDO::getChapterId));
        // 断言：课时字段按类型清洗；视频保留地址、讲师备注与试看，不保留正文
        LmsCourseLessonDO newVideo = newLessons.get(0);
        assertEquals("https://www.iocoder.cn/a.mp4", newVideo.getUrl());
        assertEquals("", newVideo.getContent());
        assertEquals("讲师备注", newVideo.getInstructorNotes());
        assertTrue(newVideo.getPreview());
        assertEquals(60, newVideo.getDuration());
        assertEquals("课时内容", newLessons.get(1).getContent());
        assertFalse(newLessons.get(2).getPublished());
        // 断言：原课程不受影响
        assertEquals(LmsCourseStatusEnum.PUBLISHED.getStatus(), courseMapper.selectById(course.getId()).getStatus());
        assertEquals(3, lessonMapper.selectListByCourseId(course.getId()).size());
    }

    @Test
    public void testImportCoursePackage_crossEnvironment() throws Exception {
        // mock 数据：启用的分类与讲师、停用的分类
        LmsCategoryDO category = createCategory();
        LmsCategoryDO disabledCategory = new LmsCategoryDO().setParentId(LmsCategoryDO.PARENT_ID_ROOT).setName("停用")
                .setSort(0).setStatus(CommonStatusEnum.DISABLE.getStatus());
        categoryMapper.insert(disabledCategory);
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        // mock 方法：只有学员部门存在且启用
        when(deptApi.getDeptMap(any())).thenReturn(Collections.singletonMap(DEPT_ID,
                new DeptRespDTO().setId(DEPT_ID).setStatus(CommonStatusEnum.ENABLE.getStatus())));
        // 准备参数：分类、讲师、部门、证书模板部分不存在；作业与外链课时携带无效字段；布尔字段未填写
        LmsCoursePackageBO.Lesson homework = new LmsCoursePackageBO.Lesson().setName("课后作业")
                .setType(LmsLessonTypeEnum.HOMEWORK.getType()).setUrl("https://www.iocoder.cn/x").setContent("作业要求")
                .setDuration(100).setPreview(true).setCompleteOnSubmit(true);
        LmsCoursePackageBO.Lesson link = new LmsCoursePackageBO.Lesson().setName("外链")
                .setType(LmsLessonTypeEnum.LINK.getType()).setUrl("https://www.iocoder.cn/y").setContent("多余正文");
        LmsCoursePackageBO coursePackage = new LmsCoursePackageBO().setSchemaVersion(LmsCoursePackageBO.SCHEMA_VERSION)
                .setName("跨环境课程")
                .setCategoryIds(Arrays.asList(category.getId(), disabledCategory.getId(), 999L))
                .setLecturerIds(Arrays.asList(lecturer.getId(), 888L))
                .setDeptIds(Arrays.asList(DEPT_ID, OTHER_DEPT_ID))
                .setCertificateTemplateId(777L)
                .setChapters(Collections.singletonList(new LmsCoursePackageBO.Chapter().setName("第一章")
                        .setLessons(Arrays.asList(homework, link))));

        // 调用
        Long id = courseService.importCoursePackage(new ByteArrayInputStream(
                buildPackageZip("course.json", JsonUtils.toJsonByte(coursePackage))));
        // 断言：不存在或停用的关联被忽略，证书模板不存在时不发证
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertEquals(Collections.singletonList(category.getId()), newCourse.getCategoryIds());
        assertEquals(Collections.singletonList(lecturer.getId()), newCourse.getLecturerIds());
        assertEquals(Collections.singletonList(DEPT_ID), newCourse.getDeptIds());
        assertEquals(0L, newCourse.getCertificateTemplateId());
        // 断言：未填写的布尔字段使用默认值
        assertTrue(newCourse.getAllowDrag());
        assertTrue(newCourse.getAllowSpeed());
        assertFalse(newCourse.getSequential());
        assertFalse(newCourse.getDisableSelfLearning());
        assertEquals(0, newCourse.getSort());
        assertEquals(2, newCourse.getLessonCount());
        assertEquals(0, newCourse.getTotalDuration());
        // 断言：作业课时没有地址、时长与试看，保留提交即完课；外链课时没有正文
        List<LmsCourseLessonDO> newLessons = lessonMapper.selectListByCourseId(id);
        assertEquals(2, newLessons.size());
        LmsCourseLessonDO newHomework = newLessons.get(0);
        assertEquals("", newHomework.getUrl());
        assertEquals("作业要求", newHomework.getContent());
        assertEquals(0, newHomework.getDuration());
        assertFalse(newHomework.getPreview());
        assertTrue(newHomework.getCompleteOnSubmit());
        LmsCourseLessonDO newLink = newLessons.get(1);
        assertEquals("https://www.iocoder.cn/y", newLink.getUrl());
        assertEquals("", newLink.getContent());
        assertFalse(newLink.getCompleteOnSubmit());
    }

    @Test
    public void testImportCoursePackage_nameTruncated() throws Exception {
        // 准备参数：课程名称超长
        LmsCoursePackageBO coursePackage = new LmsCoursePackageBO().setName(StrUtil.repeat('安', 200));

        // 调用
        Long id = courseService.importCoursePackage(new ByteArrayInputStream(
                buildPackageZip("course.json", JsonUtils.toJsonByte(coursePackage))));
        // 断言：名称截断到最大长度，没有章节与课时
        LmsCourseDO newCourse = courseMapper.selectById(id);
        assertEquals(StrUtil.repeat('安', LmsCourseDO.NAME_MAX_LENGTH), newCourse.getName());
        assertEquals(0, newCourse.getLessonCount());
        assertTrue(chapterMapper.selectListByCourseId(id).isEmpty());
    }

    @Test
    public void testImportCoursePackage_invalid() throws Exception {
        // 调用，并断言异常：不是 ZIP 文件
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(
                "not a zip".getBytes(StandardCharsets.UTF_8))), COURSE_PACKAGE_INVALID, "缺少 course.json");

        // 调用，并断言异常：缺少 course.json
        byte[] otherZip = buildPackageZip("other.json", "{}".getBytes(StandardCharsets.UTF_8));
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(otherZip)),
                COURSE_PACKAGE_INVALID, "缺少 course.json");

        // 调用，并断言异常：JSON 解析失败
        byte[] brokenZip = buildPackageZip("course.json", "{".getBytes(StandardCharsets.UTF_8));
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(brokenZip)),
                COURSE_PACKAGE_INVALID, "course.json 解析失败");

        // 调用，并断言异常：课程名称为空
        byte[] blankNameZip = buildPackageZip("course.json", JsonUtils.toJsonByte(new LmsCoursePackageBO().setName(" ")));
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(blankNameZip)),
                COURSE_PACKAGE_INVALID, "课程名称不能为空");

        // 调用，并断言异常：课时类型无效
        LmsCoursePackageBO invalidTypePackage = new LmsCoursePackageBO().setName("安全生产")
                .setChapters(Collections.singletonList(new LmsCoursePackageBO.Chapter().setName("第一章")
                        .setLessons(Collections.singletonList(new LmsCoursePackageBO.Lesson().setName("课时1").setType(99)))));
        byte[] invalidTypeZip = buildPackageZip("course.json", JsonUtils.toJsonByte(invalidTypePackage));
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(invalidTypeZip)),
                COURSE_PACKAGE_INVALID, "课时【课时1】的类型无效");
        // 断言：没有插入课程
        assertEquals(0L, courseMapper.selectCount());
    }

    @Test
    public void testImportCoursePackage_tooLarge() throws Exception {
        // 准备参数：course.json 超过 10 MB
        byte[] content = new byte[10 * 1024 * 1024 + 1];
        Arrays.fill(content, (byte) ' ');
        byte[] zip = buildPackageZip("course.json", content);

        // 调用，并断言异常
        assertServiceException(() -> courseService.importCoursePackage(new ByteArrayInputStream(zip)),
                COURSE_PACKAGE_TOO_LARGE);
    }

    @Test
    public void testSearchCatalogCourseList() {
        // mock 数据
        LmsCourseDO nameCourse = createCourse(new LmsCourseDO().setName("安全生产")); // 名称命中，全员可见
        LmsCourseDO introCourse = createCourse(new LmsCourseDO().setName("消防演练").setIntroduction("安全知识")
                .setDeptIds(Collections.singletonList(PARENT_DEPT_ID))); // 简介命中，上级部门可见
        createCourse(new LmsCourseDO().setName("安全A").setDeptIds(Collections.singletonList(OTHER_DEPT_ID))); // 其他部门，不可见
        createCourse(new LmsCourseDO().setName("安全B").setStatus(LmsCourseStatusEnum.DRAFT.getStatus())); // 草稿，不返回
        createCourse(new LmsCourseDO().setName("安全C").setStatus(LmsCourseStatusEnum.OFFLINE.getStatus())); // 已下架，不返回
        createCourse(new LmsCourseDO().setName("安全D").setPublishTime(LocalDateTime.now().plusDays(1))); // 未到上架时间，不返回
        createCourse(new LmsCourseDO().setName("安全E").setDisableSelfLearning(true)); // 禁止自主选课，不返回
        createCourse(new LmsCourseDO().setName("消防")); // 未命中
        // mock 方法
        mockStudentDept();

        // 调用
        List<LmsCourseDO> list = courseService.searchCatalogCourseList("安全", STUDENT_ID, 10);
        // 断言：显示顺序相同时按编号倒序
        assertEquals(Arrays.asList(introCourse.getId(), nameCourse.getId()), convertList(list, LmsCourseDO::getId));

        // 调用
        List<LmsCourseDO> limitList = courseService.searchCatalogCourseList("安全", STUDENT_ID, 1);
        // 断言：按数量截取
        assertEquals(Collections.singletonList(introCourse.getId()), convertList(limitList, LmsCourseDO::getId));
    }

    @Test
    public void testGetVisibleCatalogCourseIdList() {
        // mock 数据
        LmsCourseDO course = createCourse(); // 已上架
        LmsCourseDO pastUpcoming = createCourse(new LmsCourseDO().setUpcoming(true)
                .setPublishTime(LocalDateTime.now().minusDays(1))); // 预告但已到上架时间
        createCourse(new LmsCourseDO().setUpcoming(true)); // 预告中，课时未开放
        createCourse(new LmsCourseDO().setPublishTime(LocalDateTime.now().plusDays(1))); // 未到上架时间
        createCourse(new LmsCourseDO().setDeptIds(Collections.singletonList(OTHER_DEPT_ID))); // 不可见
        createDraftCourse(); // 草稿
        // mock 方法
        mockStudentDept();

        // 调用
        List<Long> ids = courseService.getVisibleCatalogCourseIdList(STUDENT_ID);
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(course.getId(), pastUpcoming.getId())), new HashSet<>(ids));
    }

    private static byte[] buildPackageZip(String entryName, byte[] content) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream)) {
            zipOutputStream.putNextEntry(new ZipEntry(entryName));
            zipOutputStream.write(content);
            zipOutputStream.closeEntry();
        }
        return outputStream.toByteArray();
    }

    private LmsCourseDO createDraftCourse() {
        return createCourse(new LmsCourseDO().setStatus(LmsCourseStatusEnum.DRAFT.getStatus()));
    }

    private LmsCourseDO createCourse() {
        return createCourse(new LmsCourseDO());
    }

    private LmsCourseDO createCourse(LmsCourseDO course) {
        if (course.getName() == null) {
            course.setName("安全生产");
        }
        if (course.getStatus() == null) {
            course.setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        }
        if (course.getCategoryIds() == null) {
            course.setCategoryIds(Collections.singletonList(1L));
        }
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

    private LmsLecturerDO createLecturer(Long userId) {
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(userId).setName("讲师" + userId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        return lecturer;
    }

    private LmsCertificateTemplateDO createCertificateTemplate() {
        LmsCertificateTemplateDO template = new LmsCertificateTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certificateTemplateMapper.insert(template);
        return template;
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LmsPlanDO plan = new LmsPlanDO().setName("新员工培训").setOwnerUserId(1L).setDeptId(10L)
                .setStatus(status.getStatus()).setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
        return plan;
    }

    private void createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        planCourseMapper.insert(new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort));
    }

    private void createEnrollment(Long userId, Long courseId, Long planId) {
        enrollmentMapper.insert(new LmsEnrollmentDO().setUserId(userId).setDeptId(10L).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO));
    }

    private LmsCategoryDO createCategory() {
        LmsCategoryDO category = new LmsCategoryDO().setParentId(LmsCategoryDO.PARENT_ID_ROOT).setName("安全")
                .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        return category;
    }

    private void mockStudentDept() {
        // 学员在子部门，上级部门为 PARENT_DEPT_ID
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID));
        when(deptApi.getParentDeptList(eq(DEPT_ID))).thenReturn(Collections.singletonList(new DeptRespDTO().setId(PARENT_DEPT_ID)));
    }

    private static LmsCourseSaveReqVO buildSaveReqVO(Long categoryId, List<Long> lecturerIds) {
        return new LmsCourseSaveReqVO().setName("安全生产").setCategoryIds(Collections.singletonList(categoryId)).setLecturerIds(lecturerIds)
                .setDisableSelfLearning(false).setSequential(false).setAllowDrag(true).setAllowSpeed(true)
                .setCredit(BigDecimal.ZERO).setCertificateTemplateId(0L).setCertificateValidDays(0).setSort(0);
    }

}
