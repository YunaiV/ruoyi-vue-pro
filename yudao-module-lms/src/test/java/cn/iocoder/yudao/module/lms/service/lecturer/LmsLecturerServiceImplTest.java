package cn.iocoder.yudao.module.lms.service.lecturer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_IS_DISABLE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsLecturerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsLecturerServiceImpl.class, LmsCourseServiceImpl.class})
public class LmsLecturerServiceImplTest extends BaseDbUnitTest {

    /**
     * 讲师用户编号
     */
    private static final Long TEACHER_ID = 200L;
    /**
     * 另一讲师用户编号
     */
    private static final Long OTHER_TEACHER_ID = 201L;
    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 学员所在部门编号
     */
    private static final Long DEPT_ID = 10L;
    /**
     * 其他部门编号
     */
    private static final Long OTHER_DEPT_ID = 99L;

    @Resource
    private LmsLecturerServiceImpl lecturerService;

    @Resource
    private LmsLecturerMapper lecturerMapper;
    @Resource
    private LmsCourseMapper courseMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsPlanScheduleService planScheduleService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    @Test
    public void testCreateLecturer_internal() {
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(null, TEACHER_ID);

        // 调用
        Long id = lecturerService.createLecturer(reqVO);
        // 断言
        assertNotNull(id);
        assertPojoEquals(reqVO, lecturerMapper.selectById(id), "id");
        verify(adminUserApi).validateUser(eq(TEACHER_ID));
    }

    @Test
    public void testCreateLecturer_external() {
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(null, null);

        // 调用
        Long id = lecturerService.createLecturer(reqVO);
        // 断言
        LmsLecturerDO lecturer = lecturerMapper.selectById(id);
        assertPojoEquals(reqVO, lecturer, "id");
        assertNull(lecturer.getUserId());
    }

    @Test
    public void testCreateLecturer_userDuplicate() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(null, TEACHER_ID);

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.createLecturer(reqVO), LECTURER_USER_DUPLICATE, lecturer.getName());
        // 断言：没有新增讲师
        assertEquals(1, lecturerMapper.selectCount());
    }

    @Test
    public void testUpdateLecturer_keepUser() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(id, TEACHER_ID);

        // 调用
        lecturerService.updateLecturer(reqVO);
        // 断言
        assertPojoEquals(reqVO, lecturerMapper.selectById(id));
    }

    @Test
    public void testUpdateLecturer_userDuplicate() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        LmsLecturerDO otherLecturer = createLecturer(OTHER_TEACHER_ID);
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(id, OTHER_TEACHER_ID);

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.updateLecturer(reqVO),
                LECTURER_USER_DUPLICATE, otherLecturer.getName());
        // 断言：讲师的用户不变
        assertEquals(TEACHER_ID, lecturerMapper.selectById(id).getUserId());
    }

    @Test
    public void testUpdateLecturer_internalToExternal() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        Long otherId = createLecturer(OTHER_TEACHER_ID).getId();
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(id, null);

        // 调用
        lecturerService.updateLecturer(reqVO);
        // 断言：用户编号置空，其他讲师不受影响
        LmsLecturerDO lecturer = lecturerMapper.selectById(id);
        assertPojoEquals(reqVO, lecturer);
        assertNull(lecturer.getUserId());
        assertEquals(OTHER_TEACHER_ID, lecturerMapper.selectById(otherId).getUserId());
    }

    @Test
    public void testUpdateLecturerStatus_success() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();

        // 调用：停用
        lecturerService.updateLecturerStatus(id, CommonStatusEnum.DISABLE.getStatus());
        // 断言：只更新状态
        LmsLecturerDO lecturer = lecturerMapper.selectById(id);
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), lecturer.getStatus());
        assertEquals(TEACHER_ID, lecturer.getUserId());

        // 调用：启用
        lecturerService.updateLecturerStatus(id, CommonStatusEnum.ENABLE.getStatus());
        // 断言
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), lecturerMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateLecturerStatus_userDisabled() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        // mock 方法：关联的用户已停用
        when(adminUserApi.validateUser(eq(TEACHER_ID))).thenThrow(exception(USER_IS_DISABLE, "王老师"));

        // 调用
        lecturerService.updateLecturerStatus(id, CommonStatusEnum.DISABLE.getStatus());
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), lecturerMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateLecturerStatus_notExists() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.updateLecturerStatus(id + 1, CommonStatusEnum.DISABLE.getStatus()),
                LECTURER_NOT_EXISTS);
        // 断言：已有讲师的状态未变
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), lecturerMapper.selectById(id).getStatus());
    }

    @Test
    public void testDeleteLecturer_success() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        Long otherId = createLecturer(OTHER_TEACHER_ID).getId();
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(otherId)));

        // 调用
        lecturerService.deleteLecturer(id);
        // 断言：只删除指定的讲师
        assertNull(lecturerMapper.selectById(id));
        assertNotNull(lecturerMapper.selectById(otherId));
    }

    @Test
    public void testDeleteLecturer_usedByCourse() {
        // mock 数据：非主讲的讲师
        Long id = createLecturer(TEACHER_ID).getId();
        Long mainLecturerId = createLecturer(OTHER_TEACHER_ID).getId();
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(mainLecturerId, id)));

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.deleteLecturer(id), LECTURER_USED_BY_COURSE);
        // 断言：讲师未被删除
        assertNotNull(lecturerMapper.selectById(id));
    }

    @Test
    public void testDeleteLecturer_usedBySchedule() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();
        // mock 方法
        when(planScheduleService.getScheduleCountByLecturerId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.deleteLecturer(id), LECTURER_USED_BY_SCHEDULE);
        // 断言：讲师未被删除
        assertNotNull(lecturerMapper.selectById(id));
    }

    @Test
    public void testValidateLecturerList_success() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();

        // 调用，并断言
        assertDoesNotThrow(() -> lecturerService.validateLecturerList(Collections.singletonList(id)));
    }

    @Test
    public void testValidateLecturerList_notExists() {
        // mock 数据
        Long id = createLecturer(TEACHER_ID).getId();

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.validateLecturerList(Arrays.asList(id, id + 1)), LECTURER_NOT_EXISTS);
    }

    @Test
    public void testValidateLecturerList_disabled() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        disableLecturer(lecturer.getId());

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.validateLecturerList(Collections.singletonList(lecturer.getId())),
                LECTURER_DISABLED, lecturer.getName());
    }

    @Test
    public void testGetLecturerPage_external() {
        // mock 数据
        Long internalId = createLecturer(TEACHER_ID).getId();
        Long externalId = createLecturer(null).getId();

        // 调用：外聘讲师
        PageResult<LmsLecturerDO> externalPage = lecturerService.getLecturerPage(
                new LmsLecturerPageReqVO().setExternal(true));
        // 断言
        assertEquals(1, externalPage.getTotal());
        assertEquals(externalId, externalPage.getList().get(0).getId());

        // 调用：内部讲师
        PageResult<LmsLecturerDO> internalPage = lecturerService.getLecturerPage(
                new LmsLecturerPageReqVO().setExternal(false));
        // 断言
        assertEquals(1, internalPage.getTotal());
        assertEquals(internalId, internalPage.getList().get(0).getId());
    }

    @Test
    public void testGetLecturerListByStatus() {
        // mock 数据
        Long enabledId = createLecturer(TEACHER_ID).getId();
        Long disabledId = createLecturer(OTHER_TEACHER_ID).getId();
        disableLecturer(disabledId);

        // 调用：状态为空
        List<LmsLecturerDO> list = lecturerService.getLecturerListByStatus(null);
        // 断言：返回全部，按编号倒序
        assertEquals(2, list.size());
        assertEquals(disabledId, list.get(0).getId());
        assertEquals(enabledId, list.get(1).getId());

        // 调用：按状态筛选
        List<LmsLecturerDO> enabledList = lecturerService.getLecturerListByStatus(CommonStatusEnum.ENABLE.getStatus());
        // 断言
        assertEquals(1, enabledList.size());
        assertEquals(enabledId, enabledList.get(0).getId());
    }

    @Test
    public void testGetLecturerMap() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        createLecturer(OTHER_TEACHER_ID);

        // 调用
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(Collections.singleton(lecturer.getId()));
        // 断言：只返回指定的讲师
        assertEquals(1, lecturerMap.size());
        assertEquals(lecturer.getName(), lecturerMap.get(lecturer.getId()).getName());

        // 调用，并断言：编号为空时返回空 Map
        assertTrue(lecturerService.getLecturerMap(Collections.<Long>emptySet()).isEmpty());
    }

    @Test
    public void testGetCourseCountMap() {
        // mock 数据
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(1L, 2L)));
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(3L, 1L)));
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(11L)));

        // 调用
        Map<Long, Integer> courseCountMap = lecturerService.getCourseCountMap(Arrays.asList(1L, 2L, 4L));
        // 断言：只统计指定的讲师，没有课程的讲师不返回
        assertEquals(2, courseCountMap.size());
        assertEquals(2, courseCountMap.get(1L));
        assertEquals(1, courseCountMap.get(2L));
    }

    @Test
    public void testGetCatalogLecturerPage() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        LmsLecturerDO disabled = createLecturer(OTHER_TEACHER_ID); // 已停用，不匹配
        disableLecturer(disabled.getId());
        createLecturer(null); // 姓名不匹配

        // 调用：不传姓名
        PageResult<LmsLecturerDO> pageResult = lecturerService.getCatalogLecturerPage(new LmsPortalLecturerPageReqVO());
        // 断言：只返回启用的讲师
        assertEquals(2, pageResult.getTotal());
        assertFalse(convertList(pageResult.getList(), LmsLecturerDO::getId).contains(disabled.getId()));

        // 调用：按姓名搜索
        PageResult<LmsLecturerDO> namePage = lecturerService.getCatalogLecturerPage(
                new LmsPortalLecturerPageReqVO().setName(String.valueOf(TEACHER_ID)));
        // 断言
        assertEquals(1, namePage.getTotal());
        assertEquals(lecturer.getId(), namePage.getList().get(0).getId());
    }

    @Test
    public void testValidateCatalogLecturer_success() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);

        // 调用
        LmsLecturerDO result = lecturerService.validateCatalogLecturer(lecturer.getId());
        // 断言
        assertEquals(lecturer.getId(), result.getId());
    }

    @Test
    public void testValidateCatalogLecturer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> lecturerService.validateCatalogLecturer(-1L), LECTURER_NOT_EXISTS);
    }

    @Test
    public void testValidateCatalogLecturer_disabled() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        disableLecturer(lecturer.getId());

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.validateCatalogLecturer(lecturer.getId()),
                LECTURER_DISABLED, lecturer.getName());
    }

    @Test
    public void testGetCatalogCourseCountMap() {
        // mock 数据
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(1L, 2L)));
        createCourse(new LmsCourseDO().setLecturerIds(Arrays.asList(3L, 1L)));
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus())); // 草稿，不统计
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(1L))
                .setStatus(LmsCourseStatusEnum.OFFLINE.getStatus())); // 已下架，不统计
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(2L))
                .setDisableSelfLearning(true)); // 仅计划指派，不统计
        createCourse(new LmsCourseDO().setLecturerIds(Collections.singletonList(2L))
                .setDeptIds(Collections.singletonList(OTHER_DEPT_ID))); // 学员不在可见部门，不统计
        // mock 方法
        when(adminUserApi.validateUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID).setDeptId(DEPT_ID));

        // 调用
        Map<Long, Integer> courseCountMap = lecturerService.getCatalogCourseCountMap(Arrays.asList(1L, 2L, 4L), STUDENT_ID);
        // 断言：只统计已发布、开放自主选课且学员可见的课程，没有开放课程的讲师不返回
        assertEquals(2, courseCountMap.size());
        assertEquals(2, courseCountMap.get(1L));
        assertEquals(1, courseCountMap.get(2L));

        // 调用，并断言：编号为空时返回空 Map
        assertTrue(lecturerService.getCatalogCourseCountMap(Collections.<Long>emptySet(), STUDENT_ID).isEmpty());
    }

    private static LmsLecturerSaveReqVO buildSaveReqVO(Long id, Long userId) {
        return new LmsLecturerSaveReqVO().setId(id).setUserId(userId).setName("王小明").setMobile("15601691300")
                .setPosition("高级讲师").setAvatar("https://www.iocoder.cn/a.png").setIntroduction("十年授课经验")
                .setSort(1).setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private LmsLecturerDO createLecturer(Long userId) {
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(userId).setName("讲师" + userId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        return lecturer;
    }

    private void createCourse(LmsCourseDO course) {
        if (course.getStatus() == null) {
            course.setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        }
        course.setName("安全生产").setCategoryIds(Collections.singletonList(1L));
        courseMapper.insert(course);
    }

    private void disableLecturer(Long id) {
        lecturerMapper.updateById(new LmsLecturerDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));
    }

}
