package cn.iocoder.yudao.module.lms.service.lecturer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_IS_DISABLE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link LmsLecturerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({LmsLecturerServiceImpl.class, LmsCourseServiceImpl.class, LmsPlanScheduleServiceImpl.class})
public class LmsLecturerServiceImplTest extends BaseDbUnitTest {

    private static final Long TEACHER_ID = 200L;
    private static final Long OTHER_TEACHER_ID = 201L;

    @Resource
    private LmsLecturerServiceImpl lecturerService;

    @Resource
    private LmsLecturerMapper lecturerMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanScheduleMapper scheduleMapper;

    @MockitoBean
    private LmsCategoryService categoryService;
    @MockitoBean
    private LmsCertificateTemplateService certificateTemplateService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private LmsSignTokenRedisDAO signTokenRedisDAO;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateLecturer_internal() {
        // 准备参数
        LmsLecturerSaveReqVO reqVO = buildSaveReqVO(null, TEACHER_ID);

        // 调用
        Long id = lecturerService.createLecturer(reqVO);
        // 断言
        assertNotNull(id);
        assertPojoEquals(reqVO, lecturerMapper.selectById(id), "id");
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
        when(adminUserApi.validateUser(TEACHER_ID)).thenThrow(exception(USER_IS_DISABLE, "王老师"));

        // 调用
        lecturerService.updateLecturerStatus(id, CommonStatusEnum.DISABLE.getStatus());
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), lecturerMapper.selectById(id).getStatus());
    }

    @Test
    public void testUpdateLecturerStatus_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> lecturerService.updateLecturerStatus(1L, CommonStatusEnum.DISABLE.getStatus()),
                LECTURER_NOT_EXISTS);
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
    }

    @Test
    public void testDeleteLecturer_usedBySchedule() {
        // mock 数据
        LmsLecturerDO lecturer = createLecturer(TEACHER_ID);
        Long planId = createPlan(LmsPlanStatusEnum.DRAFT).getId();
        createSchedule(planId, lecturer, LocalDateTime.now().plusDays(1).withNano(0));

        // 调用，并断言异常
        assertServiceException(() -> lecturerService.deleteLecturer(lecturer.getId()), LECTURER_USED_BY_SCHEDULE);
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
        courseMapper.insert(course.setName("安全生产").setCategoryId(1L)
                .setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()));
    }

    private LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LmsPlanDO plan = new LmsPlanDO().setName("新员工培训").setOwnerUserId(1L).setDeptId(10L)
                .setStatus(status.getStatus()).setStartTime(now.minusDays(1)).setEndTime(now.plusDays(7))
                .setScopeType(LmsPlanScopeTypeEnum.USER.getType()).setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        planMapper.insert(plan);
        return plan;
    }

    private void createSchedule(Long planId, LmsLecturerDO lecturer, LocalDateTime startTime) {
        scheduleMapper.insert(new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(lecturer.getId()).setLecturerName(lecturer.getName())
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus()));
    }

    private void disableLecturer(Long id) {
        lecturerMapper.updateById(new LmsLecturerDO().setId(id).setStatus(CommonStatusEnum.DISABLE.getStatus()));
    }

}
