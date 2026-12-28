package cn.iocoder.yudao.module.lms.service;

import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.lms.dal.dataobject.cert.LmsCertTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.cert.LmsCertTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.lecturer.LmsLecturerMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.*;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.framework.lms.config.LmsConfiguration;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertTemplateServiceImpl;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertificatePdfRenderer;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertificateServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonServiceImpl;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseServiceImpl;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerServiceImpl;
import cn.iocoder.yudao.module.lms.service.permission.LmsDeptPermissionServiceImpl;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanAttendanceServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanServiceImpl;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsCreditRecordServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteServiceImpl;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnServiceImpl;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaServiceImpl;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

// TODO @AI：不要 base 基类啊；agents md 里强调下；非必要不要搞这种噢；
/**
 * LMS Service 单元测试的基类：使用真实的 Service、Mapper 与内存 DB、Redis，只模拟 system、infra 模块的 API
 *
 * @author 芋道源码
 */
@Import({LmsConfiguration.class, LmsCategoryServiceImpl.class, LmsCourseServiceImpl.class,
        LmsCourseChapterServiceImpl.class, LmsCourseLessonServiceImpl.class,
        LmsLecturerServiceImpl.class, LmsDeptPermissionServiceImpl.class, LmsTeachingPermissionServiceImpl.class,
        LmsPlanServiceImpl.class, LmsPlanUserServiceImpl.class, LmsPlanScheduleServiceImpl.class, LmsPlanAttendanceServiceImpl.class,
        LmsEnrollmentServiceImpl.class, LmsLearnServiceImpl.class, LmsCreditRecordServiceImpl.class, LmsFavoriteServiceImpl.class,
        LmsHomeworkServiceImpl.class, LmsCourseQaServiceImpl.class, LmsCertificateServiceImpl.class,
        LmsCertTemplateServiceImpl.class, LmsSignTokenRedisDAO.class})
public abstract class BaseLmsServiceTest extends BaseDbAndRedisUnitTest {

    /**
     * 拥有全部数据权限的管理员
     */
    protected static final Long ADMIN_ID = 1L;
    protected static final Long STUDENT_ID = 100L;
    protected static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 只有本人数据权限的讲师
     */
    protected static final Long TEACHER_ID = 200L;
    protected static final Long OTHER_TEACHER_ID = 201L;
    protected static final Long DEPT_ID = 10L;

    @Resource
    protected LmsCourseMapper courseMapper;
    @Resource
    protected LmsCourseChapterMapper chapterMapper;
    @Resource
    protected LmsCourseLessonMapper lessonMapper;
    @Resource
    protected LmsLecturerMapper lecturerMapper;
    @Resource
    protected LmsPlanMapper planMapper;
    @Resource
    protected LmsPlanCourseMapper planCourseMapper;
    @Resource
    protected LmsPlanUserMapper planUserMapper;
    @Resource
    protected LmsPlanScheduleMapper scheduleMapper;
    @Resource
    protected LmsEnrollmentMapper enrollmentMapper;
    @Resource
    protected LmsCertTemplateMapper certTemplateMapper;

    @Resource
    protected StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    protected AdminUserApi adminUserApi;
    @MockitoBean
    protected DeptApi deptApi;
    @MockitoBean
    protected PermissionApi permissionApi;
    @MockitoBean
    protected NotifyMessageSendApi notifyMessageSendApi;
    @MockitoBean
    protected FileApi fileApi;
    @MockitoBean
    protected LmsCertificatePdfRenderer certificatePdfRenderer;

    private final Map<Long, AdminUserRespDTO> users = new HashMap<>();

    @BeforeEach
    public void setUpBase() {
        // 清空 Redis，避免签到口令、签到失败次数影响其他用例
        stringRedisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });

        // 模拟用户
        users.clear();
        addUser(ADMIN_ID, "管理员");
        addUser(STUDENT_ID, "张三丰");
        addUser(OTHER_STUDENT_ID, "李四");
        addUser(TEACHER_ID, "王老师");
        addUser(OTHER_TEACHER_ID, "赵老师");
        when(adminUserApi.getUser(anyLong())).thenAnswer(invocation -> users.get(invocation.<Long>getArgument(0)));
        when(adminUserApi.validateUser(anyLong())).thenAnswer(invocation -> users.get(invocation.<Long>getArgument(0)));
        when(adminUserApi.getUserList(any())).thenAnswer(invocation -> invocation.<Collection<Long>>getArgument(0)
                .stream().map(users::get).filter(Objects::nonNull).collect(Collectors.toList()));
        when(adminUserApi.getUserMap(any())).thenCallRealMethod();

        // 模拟数据权限：管理员拥有全部，其他人只有本人
        when(permissionApi.getDeptDataPermission(anyLong())).thenAnswer(invocation -> {
            DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO();
            permission.setAll(ADMIN_ID.equals(invocation.<Long>getArgument(0)));
            permission.setSelf(true);
            return permission;
        });
    }

    @AfterEach
    public void clearLoginUser() {
        SecurityContextHolder.clearContext();
    }

    protected AdminUserRespDTO addUser(Long id, String nickname) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setUsername("user" + id);
        user.setNickname(nickname);
        user.setMobile("1380000" + String.format("%04d", id));
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        user.setDeptId(DEPT_ID);
        user.setPostIds(Collections.emptySet());
        users.put(id, user);
        return user;
    }

    /**
     * 模拟用户的部门数据权限
     */
    protected void mockDataPermission(Long userId, boolean all, boolean self, Long... deptIds) {
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO();
        permission.setAll(all);
        permission.setSelf(self);
        permission.setDeptIds(new HashSet<>(Arrays.asList(deptIds)));
        when(permissionApi.getDeptDataPermission(userId)).thenReturn(permission);
    }

    /**
     * 模拟管理员登录
     *
     * 数据权限会缓存在 LoginUser 中，所以每次都创建新的登录用户
     */
    protected void mockLoginUser(Long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setId(userId);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    protected LmsCourseDO createCourse() {
        return createCourse(new LmsCourseDO());
    }

    protected LmsCourseDO createCourse(LmsCourseDO course) {
        if (course.getName() == null) {
            course.setName("安全生产");
        }
        if (course.getStatus() == null) {
            course.setStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        }
        courseMapper.insert(course.setCategoryId(1L));
        return course;
    }

    protected LmsCourseLessonDO createLesson(Long courseId, LmsLessonTypeEnum type, Integer duration, Integer sort) {
        // 每个课时使用独立的章节，按章节顺序排列
        LmsCourseChapterDO chapter = new LmsCourseChapterDO().setCourseId(courseId).setName("章节" + sort).setSort(sort);
        chapterMapper.insert(chapter);
        LmsCourseLessonDO lesson = new LmsCourseLessonDO().setCourseId(courseId).setChapterId(chapter.getId()).setName("课时" + sort)
                .setType(type.getType()).setContent("课时内容").setDuration(duration).setSort(sort);
        lessonMapper.insert(lesson);
        return lesson;
    }

    protected LmsEnrollmentDO createEnrollment(Long userId, Long courseId, Long planId) {
        LmsEnrollmentDO enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(DEPT_ID).setCourseId(courseId)
                .setPlanId(planId).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setProgress(BigDecimal.ZERO);
        enrollmentMapper.insert(enrollment);
        return enrollment;
    }

    protected LmsLecturerDO createLecturer(Long userId) {
        LmsLecturerDO lecturer = new LmsLecturerDO().setUserId(userId).setName("讲师" + userId)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        lecturerMapper.insert(lecturer);
        return lecturer;
    }

    protected void bindLecturer(Long courseId, Long lecturerId) {
        courseMapper.updateById(new LmsCourseDO().setId(courseId).setLecturerIds(Collections.singletonList(lecturerId)));
    }

    protected LmsPlanDO createPlan(LmsPlanStatusEnum status) {
        return createPlan(new LmsPlanDO().setStatus(status.getStatus()));
    }

    protected LmsPlanDO createPlan(LmsPlanDO plan) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        plan.setName("新员工培训").setOwnerUserId(ADMIN_ID).setDeptId(DEPT_ID);
        if (plan.getStartTime() == null) {
            plan.setStartTime(now.minusDays(1));
        }
        if (plan.getEndTime() == null) {
            plan.setEndTime(now.plusDays(7));
        }
        if (plan.getScopeType() == null) {
            plan.setScopeType(LmsPlanScopeTypeEnum.USER.getType());
        }
        if (plan.getJoinMode() == null) {
            plan.setJoinMode(LmsPlanJoinModeEnum.ASSIGN.getMode());
        }
        planMapper.insert(plan);
        return planMapper.selectById(plan.getId());
    }

    protected LmsPlanCourseDO createPlanCourse(Long planId, Long courseId, Boolean required, Integer sort) {
        LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(planId).setCourseId(courseId)
                .setRequired(required).setSort(sort);
        planCourseMapper.insert(planCourse);
        return planCourse;
    }

    protected LmsPlanUserDO createPlanUser(Long planId, Long userId, LmsPlanUserStatusEnum status) {
        LmsPlanUserDO planUser = new LmsPlanUserDO().setPlanId(planId).setUserId(userId).setDeptId(DEPT_ID)
                .setSource(LmsPlanUserSourceEnum.ASSIGN.getSource()).setStatus(status.getStatus())
                .setEnrollTime(LocalDateTime.now());
        planUserMapper.insert(planUser);
        return planUser;
    }

    protected LmsPlanScheduleDO createSchedule(Long planId, LmsLecturerDO lecturer, LocalDateTime startTime) {
        LmsPlanScheduleDO schedule = new LmsPlanScheduleDO().setPlanId(planId).setCourseId(0L).setTitle("线下授课")
                .setType(LmsPlanScheduleTypeEnum.OFFLINE.getType()).setRequired(true)
                .setStartTime(startTime).setEndTime(startTime.plusHours(2)).setLateMinutes(0)
                .setLecturerId(lecturer.getId()).setLecturerName(lecturer.getName())
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        scheduleMapper.insert(schedule);
        return schedule;
    }

    protected LmsCertTemplateDO createCertTemplate() {
        LmsCertTemplateDO template = new LmsCertTemplateDO().setName("通用培训模板")
                .setTitle("培训证书").setContent("{userName} 已完成 {sourceTitle}").setIssuerName("培训中心");
        certTemplateMapper.insert(template);
        return template;
    }

    /**
     * 查询学员的计划状态
     */
    protected Integer getPlanUserStatus(Long planId, Long userId) {
        List<LmsPlanUserDO> planUsers = planUserMapper.selectListByPlanIdAndUserIds(planId, Collections.singleton(userId));
        return planUsers.isEmpty() ? null : planUsers.get(0).getStatus();
    }

}
