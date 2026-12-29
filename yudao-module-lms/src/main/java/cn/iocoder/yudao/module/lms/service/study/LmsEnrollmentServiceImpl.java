package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 选课 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsEnrollmentServiceImpl implements LmsEnrollmentService {

    /**
     * 批量刷新选课进度时，每批查询的数量
     */
    private static final int REFRESH_BATCH_SIZE = 100;

    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsFavoriteService favoriteService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsLearnService learnService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanUserService planUserService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCertificateService certificateService;
    @Resource
    private LmsCreditRecordService creditRecordService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定课程后，读取最新的选课
    public Long joinCourse(Long courseId, Long userId) {
        // 1. 锁定课程并校验开放自主选课；锁定后再查询选课，避免并发重复选课
        courseService.validateCourseExistsForUpdate(courseId);
        courseService.validateCatalogCourse(courseId);

        // 2.1 已退课的原行复活
        Long deptId = getUserDeptId(userId);
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(userId, courseId, LmsEnrollmentDO.PLAN_ID_NONE);
        if (enrollment != null) {
            // 未退课时不执行更新，避免等待选课行锁，与完课结算（先锁选课、再锁课程）互相死锁
            if (ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                    || enrollmentMapper.updateRejoinByIdAndWithdrawn(enrollment.getId(), getRejoinStatus(enrollment), deptId, null) == 0) {
                throw exception(ENROLLMENT_ALREADY_EXISTS);
            }
            return enrollment.getId();
        }
        // 2.2 插入选课
        enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(deptId).setCourseId(courseId)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());
        enrollmentMapper.insert(enrollment);
        return enrollment.getId();
    }

    /**
     * 获得学员选课时的部门编号
     *
     * @param userId 学员用户编号
     * @return 部门编号；用户不存在或没有部门时为 0
     */
    private Long getUserDeptId(Long userId) {
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        return user == null ? 0L : ObjUtil.defaultIfNull(user.getDeptId(), 0L);
    }

    /**
     * 获得退课的选课恢复后的状态：退课前没有学习过为未开始，否则为学习中
     *
     * @param enrollment 已退课的选课
     * @return 恢复后的状态
     */
    private static Integer getRejoinStatus(LmsEnrollmentDO enrollment) {
        return enrollment.getStartTime() == null ? LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()
                : LmsEnrollmentStatusEnum.LEARNING.getStatus();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createPlanEnrollments(LmsPlanDO plan, List<LmsPlanCourseDO> planCourses, Map<Long, Long> userDeptMap) {
        if (CollUtil.isEmpty(planCourses) || CollUtil.isEmpty(userDeptMap)) {
            return;
        }
        // 1. 查询已有选课
        List<LmsEnrollmentDO> existsEnrollments = enrollmentMapper.selectListByPlanIdAndUserIds(plan.getId(), userDeptMap.keySet());
        Map<String, LmsEnrollmentDO> existsMap = convertMap(existsEnrollments,
                enrollment -> enrollment.getUserId() + "_" + enrollment.getCourseId());

        // 2. 新增选课，已退课的原行复活
        List<LmsEnrollmentDO> createList = new ArrayList<>();
        userDeptMap.forEach((userId, deptId) -> planCourses.forEach(planCourse -> {
            LocalDateTime deadline = ObjUtil.defaultIfNull(planCourse.getDeadlineTime(), plan.getEndTime());
            LmsEnrollmentDO exists = existsMap.get(userId + "_" + planCourse.getCourseId());
            if (exists == null) {
                createList.add(new LmsEnrollmentDO().setUserId(userId).setDeptId(deptId).setCourseId(planCourse.getCourseId())
                        .setPlanId(plan.getId()).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setDeadline(deadline));
            } else if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(exists.getStatus())) {
                enrollmentMapper.updateRejoinByIdAndWithdrawn(exists.getId(), getRejoinStatus(exists), deptId, deadline);
            }
        }));
        if (CollUtil.isNotEmpty(createList)) {
            enrollmentMapper.insertBatch(createList);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawPlanEnrollments(Long planId, Long userId) {
        // 1. 查询学员的计划选课
        // TODO DONE @AI：先查询出来变量，再去 for 循环；agents md 加下；已先接 enrollments 变量再循环，全模块同类写法一并调整
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(userId, planId);

        // 2. 逐条退课；已完成的选课不处理
        LocalDateTime now = LocalDateTime.now();
        enrollments.forEach(enrollment -> enrollmentMapper.updateWithdrawByIdAndUnfinished(enrollment.getId(), now));
    }

    @Override
    public void withdrawEnrollment(Long id) {
        // 1.1 校验存在
        LmsEnrollmentDO enrollment = validateEnrollmentExists(id);
        // 1.2 校验是自主选课
        if (ObjUtil.notEqual(enrollment.getPlanId(), LmsEnrollmentDO.PLAN_ID_NONE)) {
            throw exception(ENROLLMENT_PLAN_CANNOT_WITHDRAW);
        }

        // 2. 退课
        if (enrollmentMapper.updateWithdrawByIdAndUnfinished(id, LocalDateTime.now()) == 0) {
            throw exception(ENROLLMENT_CANNOT_WITHDRAW);
        }
    }

    @Override
    public void updatePlanEnrollmentDeadline(Long planId, Long courseId, LocalDateTime deadline) {
        enrollmentMapper.updateListDeadlineByPlanIdAndCourseIdAndUnfinished(planId, courseId, deadline);
    }

    @Override
    public LmsEnrollmentDO validateEnrollmentExists(Long id) {
        LmsEnrollmentDO enrollment = enrollmentMapper.selectById(id);
        if (enrollment == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        return enrollment;
    }

    @Override
    public LmsEnrollmentDO validateEnrollmentForUpdate(Long id) {
        // 1. 锁定选课，校验存在
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByIdForUpdate(id);
        if (enrollment == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        // 2. 校验未退课
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        return enrollment;
    }

    @Override
    public LmsEnrollmentDO updateEnrollmentLastStudy(LmsEnrollmentDO enrollment, Long lastLessonId) {
        // 1. 更新选课；首次学习时，从未开始变为学习中
        LocalDateTime now = LocalDateTime.now();
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setId(enrollment.getId()).setLastLessonId(lastLessonId)
                .setLastStudyTime(now).setStartTime(ObjUtil.defaultIfNull(enrollment.getStartTime(), now))
                .setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus().equals(enrollment.getStatus())
                        ? LmsEnrollmentStatusEnum.LEARNING.getStatus() : enrollment.getStatus());
        enrollmentMapper.updateById(updateObj);

        // 2. 返回更新后的选课
        enrollment.setLastLessonId(lastLessonId).setLastStudyTime(now)
                .setStartTime(updateObj.getStartTime()).setStatus(updateObj.getStatus());
        return enrollment;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public LmsEnrollmentDO refreshEnrollmentProgress(Long id, Long lastLessonId) {
        // 1. 锁定选课；已退课的不再刷新
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByIdForUpdate(id);
        if (enrollment == null) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            return enrollment;
        }

        // 2. 汇总课时学习记录；已完课的不因新增课时回退
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(enrollment.getCourseId());
        Set<Long> lessonIds = convertSet(lessons, LmsCourseLessonDO::getId);
        List<LmsLessonRecordDO> records = learnService.getLessonRecordList(id);
        records = filterList(records, record -> lessonIds.contains(record.getLessonId()));
        int finishedCount = filterList(records, record -> Boolean.TRUE.equals(record.getFinished())).size();
        boolean oldFinished = LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus());
        boolean finished = oldFinished || (!lessonIds.isEmpty() && finishedCount >= lessonIds.size());

        // 3. 更新选课
        LocalDateTime now = LocalDateTime.now();
        int oldFinishedCount = ObjUtil.defaultIfNull(enrollment.getFinishedLessonCount(), 0);
        enrollment.setFinishedLessonCount(finishedCount)
                .setEffectiveDuration(records.stream().mapToInt(record -> ObjUtil.defaultIfNull(record.getEffectiveDuration(), 0)).sum())
                .setProgress(finished ? new BigDecimal("100") : getPercent(finishedCount, lessonIds.size()));
        if (finished) {
            enrollment.setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus());
        } else if (CollUtil.isNotEmpty(records) || lastLessonId != null) {
            enrollment.setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus());
        }
        if (finished && !oldFinished) {
            enrollment.setFinishTime(now);
        }
        if (lastLessonId != null) {
            enrollment.setLastLessonId(lastLessonId).setLastStudyTime(now)
                    .setStartTime(ObjUtil.defaultIfNull(enrollment.getStartTime(), now));
        }
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(id).setStatus(enrollment.getStatus())
                .setProgress(enrollment.getProgress()).setFinishedLessonCount(enrollment.getFinishedLessonCount())
                .setEffectiveDuration(enrollment.getEffectiveDuration()).setLastLessonId(enrollment.getLastLessonId())
                .setStartTime(enrollment.getStartTime()).setLastStudyTime(enrollment.getLastStudyTime())
                .setFinishTime(enrollment.getFinishTime()));

        // 4. 同事务联动学分、证书与培训计划
        if (finished && !oldFinished) {
            settleFinishedEnrollment(enrollment);
        } else if (finishedCount != oldFinishedCount) {
            recalculatePlanUser(enrollment);
        }
        return enrollment;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // 每条选课使用独立事务，只锁定单条选课，避免与完课结算互相死锁
    public void refreshEnrollmentListProgressByCourseId(Long courseId) {
        Long minId = 0L;
        while (true) {
            // 1. 按编号升序，查询一批学习中的选课
            List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByCourseIdAndStatusAndIdGt(courseId,
                    LmsEnrollmentStatusEnum.LEARNING.getStatus(), minId, REFRESH_BATCH_SIZE);

            // 2. 逐条刷新；单条失败不影响其他选课，学员下次学习时会重新计算
            for (LmsEnrollmentDO enrollment : enrollments) {
                try {
                    getSelf().refreshEnrollmentProgress(enrollment.getId(), null);
                } catch (Exception ex) {
                    log.error("[refreshEnrollmentListProgressByCourseId][课程({}) 选课({}) 刷新进度失败]", courseId, enrollment.getId(), ex);
                }
            }

            // 3. 没有下一批时，结束
            if (enrollments.size() < REFRESH_BATCH_SIZE) {
                return;
            }
            minId = CollUtil.getLast(enrollments).getId();
        }
    }

    /**
     * 计算进度百分比，保留 2 位小数；向下取整，避免未全部完成时显示为 100
     *
     * @param count 已完成数量
     * @param total 总数量
     * @return 进度百分比
     */
    private static BigDecimal getPercent(int count, int total) {
        return total == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(count * 100L)
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.DOWN);
    }

    /**
     * 结算完课：入账学分、颁发课程证书，并重算培训计划；重复调用不重复入账与发证
     *
     * @param enrollment 已完成的选课
     */
    private void settleFinishedEnrollment(LmsEnrollmentDO enrollment) {
        creditRecordService.createCourseCreditRecord(enrollment.getId());
        certificateService.issueCourseCertificate(enrollment.getId());
        recalculatePlanUser(enrollment);
    }

    /**
     * 重算选课所属计划的学员结业情况；自主选课不处理
     *
     * @param enrollment 选课
     */
    private void recalculatePlanUser(LmsEnrollmentDO enrollment) {
        if (ObjUtil.notEqual(enrollment.getPlanId(), LmsEnrollmentDO.PLAN_ID_NONE)) {
            planUserService.recalculatePlanUser(enrollment.getPlanId(), enrollment.getUserId());
        }
    }

    @Override
    public LmsEnrollmentDO getEnrollment(Long id) {
        return enrollmentMapper.selectById(id);
    }

    @Override
    public LmsEnrollmentDO getEnrollmentForUpdate(Long id) {
        return enrollmentMapper.selectByIdForUpdate(id);
    }

    @Override
    public Map<Long, Long> getSelfEnrollmentIdMap(Long userId, Collection<Long> courseIds) {
        if (CollUtil.isEmpty(courseIds)) {
            return Collections.emptyMap();
        }
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndCourseIds(userId, courseIds);
        return convertMap(filterList(enrollments, enrollment -> ObjUtil.equal(enrollment.getPlanId(), LmsEnrollmentDO.PLAN_ID_NONE)
                        && ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())),
                LmsEnrollmentDO::getCourseId, LmsEnrollmentDO::getId);
    }

    @Override
    public List<LmsEnrollmentDO> getEnrollmentListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return enrollmentMapper.selectListByPlanIdAndUserIds(planId, userIds);
    }

    @Override
    public List<LmsEnrollmentDO> getPlanEnrollmentList(Long userId, Collection<Long> planIds) {
        return CollUtil.isEmpty(planIds) ? Collections.emptyList() : enrollmentMapper.selectListByUserIdAndPlanIds(userId, planIds);
    }

    @Override
    public PageResult<LmsEnrollmentDO> getEnrollmentPage(LmsEnrollmentPageReqVO pageReqVO) {
        // 1.1 按昵称过滤学员
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            if (CollUtil.isEmpty(users)) {
                return PageResult.empty();
            }
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        // 1.2 按部门过滤学员，包含子部门
        Set<Long> deptIds = null;
        if (pageReqVO.getDeptId() != null) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(pageReqVO.getDeptId());
            deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.add(pageReqVO.getDeptId());
        }

        // 2. 查询选课分页
        return enrollmentMapper.selectPage(pageReqVO, userIds, deptIds);
    }

    @Override
    public PageResult<LmsEnrollmentDO> getMyEnrollmentPage(LmsPortalMyCoursePageReqVO pageReqVO, Long userId) {
        // 1. 按收藏、课程名称过滤课程
        Set<Long> courseIds = null;
        if (Boolean.TRUE.equals(pageReqVO.getOnlyFavorite())) {
            courseIds = favoriteService.getFavoriteCourseIds(userId);
        }
        if (StrUtil.isNotBlank(pageReqVO.getName())) {
            List<LmsCourseDO> courses = courseService.getCourseListByName(pageReqVO.getName());
            Set<Long> nameCourseIds = convertSet(courses, LmsCourseDO::getId);
            courseIds = courseIds == null ? nameCourseIds : CollUtil.intersectionDistinct(courseIds, nameCourseIds);
        }
        if (courseIds != null && courseIds.isEmpty()) {
            return PageResult.empty();
        }

        // 2. 查询本人选课
        return enrollmentMapper.selectPageByUserIdAndCourseIds(pageReqVO, userId, courseIds);
    }

    @Override
    public Long getEnrollmentCountByCourseId(Long courseId) {
        return enrollmentMapper.selectCountByCourseId(courseId);
    }

    @Override
    public Map<LocalDate, Long> getEnrollmentFinishCountMapGroupByDate(LocalDateTime beginTime) {
        return enrollmentMapper.selectFinishCountMapGroupByDate(beginTime);
    }

    @Override
    public Map<LocalDate, Long> getEnrollmentCreateCountMapGroupByDate(LocalDateTime beginTime) {
        return enrollmentMapper.selectCreateCountMapGroupByDate(beginTime);
    }

    @Override
    public List<LmsEnrollmentGroupStatRespBO> getEnrollmentCountGroupByDeptId() {
        return enrollmentMapper.selectCountGroupByDeptId();
    }

    @Override
    public List<LmsEnrollmentGroupStatRespBO> getTopEnrollmentCountGroupByCourseId(int limit) {
        return enrollmentMapper.selectTopCountGroupByCourseId(limit);
    }

    /**
     * 获得自身的代理对象，解决事务不生效的问题
     *
     * @return 自己
     */
    private LmsEnrollmentServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
