package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsFavoriteMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.COURSE_NOT_EXISTS;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.PORTAL_COURSE_OUT_OF_SCOPE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link LmsFavoriteServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsFavoriteServiceImpl.class, LmsCourseServiceImpl.class})
public class LmsFavoriteServiceImplTest extends BaseDbUnitTest {

    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 学员所在部门编号
     */
    private static final Long DEPT_ID = 10L;
    /**
     * 其他部门编号
     */
    private static final Long OTHER_DEPT_ID = 99L;

    @Resource
    private LmsFavoriteServiceImpl favoriteService;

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
    private LmsEnrollmentService enrollmentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateFavorite_success() {
        // mock 数据
        LmsCourseDO course = createCourse();

        // 调用
        Long id = favoriteService.createFavorite(course.getId(), STUDENT_ID);
        // 断言
        LmsFavoriteDO favorite = favoriteMapper.selectById(id);
        assertEquals(STUDENT_ID, favorite.getUserId());
        assertEquals(course.getId(), favorite.getCourseId());
    }

    @Test
    public void testCreateFavorite_exists() {
        // mock 数据：已收藏
        LmsCourseDO course = createCourse();
        LmsFavoriteDO favorite = createFavorite(STUDENT_ID, course.getId());

        // 调用
        Long id = favoriteService.createFavorite(course.getId(), STUDENT_ID);
        // 断言：返回原收藏，不重复插入
        assertEquals(favorite.getId(), id);
        assertEquals(1, favoriteMapper.selectCount());
    }

    @Test
    public void testCreateFavorite_outOfScope() {
        // mock 数据：课程仅其他部门可见
        LmsCourseDO course = createCourse(Collections.singletonList(OTHER_DEPT_ID));
        // mock 方法：学员没有该课程的选课
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID));

        // 调用，并断言异常
        assertServiceException(() -> favoriteService.createFavorite(course.getId(), STUDENT_ID), PORTAL_COURSE_OUT_OF_SCOPE);
        // 断言：没有新增收藏
        assertEquals(0, favoriteMapper.selectCount());
    }

    @Test
    public void testCreateFavorite_outOfScopeWithEnrollment() {
        // mock 数据：课程仅其他部门可见
        LmsCourseDO course = createCourse(Collections.singletonList(OTHER_DEPT_ID));
        // mock 方法：学员已通过培训计划选课
        when(enrollmentService.getActiveEnrollmentIdMap(eq(STUDENT_ID), eq(Collections.singleton(course.getId()))))
                .thenReturn(Collections.singletonMap(course.getId(), 1L));

        // 调用
        Long id = favoriteService.createFavorite(course.getId(), STUDENT_ID);
        // 断言：已选课的学员允许收藏
        assertEquals(course.getId(), favoriteMapper.selectById(id).getCourseId());
    }

    @Test
    public void testCreateFavorite_courseNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> favoriteService.createFavorite(1024L, STUDENT_ID), COURSE_NOT_EXISTS);
        // 断言：没有新增收藏
        assertEquals(0, favoriteMapper.selectCount());
    }

    @Test
    public void testDeleteFavorite_success() {
        // mock 数据：并发收藏产生的重复行，以及他人的收藏、本人收藏的其他课程
        LmsCourseDO course = createCourse();
        createFavorite(STUDENT_ID, course.getId());
        createFavorite(STUDENT_ID, course.getId());
        LmsFavoriteDO otherUser = createFavorite(OTHER_STUDENT_ID, course.getId());
        LmsFavoriteDO otherCourse = createFavorite(STUDENT_ID, createCourse().getId());

        // 调用
        favoriteService.deleteFavorite(course.getId(), STUDENT_ID);
        // 断言：重复行一并删除，其他收藏不受影响
        assertNull(favoriteMapper.selectByUserIdAndCourseId(STUDENT_ID, course.getId()));
        assertEquals(2, favoriteMapper.selectCount());
        assertNotNull(favoriteMapper.selectById(otherUser.getId()));
        assertNotNull(favoriteMapper.selectById(otherCourse.getId()));
    }

    @Test
    public void testCreateFavorite_afterDelete() {
        // mock 数据：已取消收藏
        LmsCourseDO course = createCourse();
        createFavorite(STUDENT_ID, course.getId());
        favoriteService.deleteFavorite(course.getId(), STUDENT_ID);

        // 调用
        favoriteService.createFavorite(course.getId(), STUDENT_ID);
        // 断言：逻辑删除后，允许再次收藏
        assertEquals(Collections.singleton(course.getId()), favoriteService.getFavoriteCourseIds(STUDENT_ID));
    }

    @Test
    public void testDeleteFavoriteListByCourseId() {
        // mock 数据：两名学员收藏同一课程，以及其他课程的收藏
        Long courseId = createCourse().getId();
        createFavorite(STUDENT_ID, courseId);
        createFavorite(OTHER_STUDENT_ID, courseId);
        LmsFavoriteDO otherCourse = createFavorite(STUDENT_ID, createCourse().getId());

        // 调用
        favoriteService.deleteFavoriteListByCourseId(courseId);
        // 断言：只保留其他课程的收藏
        assertEquals(1, favoriteMapper.selectCount());
        assertNotNull(favoriteMapper.selectById(otherCourse.getId()));
    }

    @Test
    public void testGetFavoriteCourseIds() {
        // mock 数据：本人与他人的收藏
        createFavorite(STUDENT_ID, 1L);
        createFavorite(OTHER_STUDENT_ID, 2L);

        // 调用，并断言：只返回本人的收藏
        assertEquals(Collections.singleton(1L), favoriteService.getFavoriteCourseIds(STUDENT_ID));
    }

    @Test
    public void testGetFavoritePage() {
        // mock 数据：本人收藏三门课程，以及他人的收藏
        createFavorite(STUDENT_ID, 1L);
        LmsFavoriteDO second = createFavorite(STUDENT_ID, 2L);
        LmsFavoriteDO third = createFavorite(STUDENT_ID, 3L);
        createFavorite(OTHER_STUDENT_ID, 4L);
        // 准备参数
        PageParam pageParam = new PageParam().setPageNo(1).setPageSize(2);

        // 调用
        PageResult<LmsFavoriteDO> pageResult = favoriteService.getFavoritePage(pageParam, STUDENT_ID);
        // 断言：只返回本人的收藏，按编号倒序分页
        assertEquals(3, pageResult.getTotal());
        assertEquals(Arrays.asList(third.getId(), second.getId()), convertList(pageResult.getList(), LmsFavoriteDO::getId));
    }

    private LmsCourseDO createCourse() {
        return createCourse(Collections.emptyList());
    }

    private LmsCourseDO createCourse(List<Long> deptIds) {
        LmsCourseDO course = new LmsCourseDO().setName("安全生产").setCategoryIds(Collections.singletonList(1L))
                .setDeptIds(deptIds).setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        courseMapper.insert(course);
        return course;
    }

    private LmsFavoriteDO createFavorite(Long userId, Long courseId) {
        LmsFavoriteDO favorite = new LmsFavoriteDO().setUserId(userId).setCourseId(courseId);
        favoriteMapper.insert(favorite);
        return favorite;
    }

}
