package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.PageUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentMatrixPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUpdateDeadlineReqVO;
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
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentMatrixRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserRankRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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
    /**
     * 学习进度矩阵未指定课程时，默认展示的热门课程数量
     */
    private static final int MATRIX_DEFAULT_COURSE_COUNT = 10;
    /**
     * 学习进度矩阵最多展示的课程数量
     */
    private static final int MATRIX_MAX_COURSE_COUNT = 20;
    /**
     * 学习进度矩阵中，同一学员同一课程有多条选课（自主选课与计划选课）时，挑选最优的一条：
     * 依次比较进度、是否已完成、已完成课时数、编号，越大越优
     */
    private static final Comparator<LmsEnrollmentDO> MATRIX_ENROLLMENT_COMPARATOR = Comparator
            .comparing(LmsEnrollmentDO::getProgress, Comparator.nullsFirst(Comparator.<BigDecimal>naturalOrder()))
            .thenComparing(enrollment -> LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus()))
            .thenComparing(enrollment -> ObjUtil.defaultIfNull(enrollment.getFinishedLessonCount(), 0))
            .thenComparing(LmsEnrollmentDO::getId);

    @Resource
    private LmsEnrollmentMapper enrollmentMapper;

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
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
    @Transactional(rollbackFor = Exception.class)
    public Long joinCourse(Long courseId, Long userId) {
        // 1.1 校验课程开放自主选课，且学员在可见部门范围内
        LmsCourseDO course = courseService.validateCatalogCourse(courseId, userId);
        // 1.2 校验课程不在即将上线预告中
        if (courseService.isCourseUpcoming(course)) {
            throw exception(PORTAL_COURSE_UPCOMING);
        }

        // 2.1 已有选课时，已退课的原行复活，否则提示已选课
        Long deptId = getUserDeptId(userId);
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(userId, courseId, LmsEnrollmentDO.PLAN_ID_NONE);
        if (enrollment != null) {
            if (ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())) {
                throw exception(ENROLLMENT_ALREADY_EXISTS);
            }
            int updateCount = enrollmentMapper.updateRejoinByIdAndWithdrawn(enrollment.getId(), getRejoinStatus(enrollment), deptId, null);
            if (updateCount == 0) {
                throw exception(ENROLLMENT_ALREADY_EXISTS);
            }
            courseService.updateCourseStudentCountIncr(courseId, 1);
            return enrollment.getId();
        }
        // 2.2 插入选课
        enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(deptId).setCourseId(courseId)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());
        enrollmentMapper.insert(enrollment);
        // 2.3 增加课程学习人次
        courseService.updateCourseStudentCountIncr(courseId, 1);
        return enrollment.getId();
    }

    @Override
    public Long joinCoursePreview(Long courseId, Long userId) {
        // 1. 校验课程存在；草稿、已下架的课程也允许试学
        courseService.validateCourseExists(courseId);

        // 2.1 已有试学选课时，直接复用
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(userId, courseId, LmsEnrollmentDO.PLAN_ID_PREVIEW);
        if (enrollment != null) {
            return enrollment.getId();
        }
        // 2.2 插入试学选课；不归属部门，避免计入部门统计
        enrollment = new LmsEnrollmentDO().setUserId(userId).setDeptId(0L).setCourseId(courseId)
                .setPlanId(LmsEnrollmentDO.PLAN_ID_PREVIEW).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus());
        enrollmentMapper.insert(enrollment);
        return enrollment.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetCoursePreview(Long courseId, Long userId) {
        // 1.1 校验课程存在
        courseService.validateCourseExists(courseId);
        // 1.2 没有试学选课时，直接返回
        LmsEnrollmentDO enrollment = enrollmentMapper.selectByUserIdAndCourseIdAndPlanId(userId, courseId, LmsEnrollmentDO.PLAN_ID_PREVIEW);
        if (enrollment == null) {
            return;
        }

        // 2.1 删除试学课时记录，以及关联的试学作业记录
        learnService.deletePreviewLessonRecordsByEnrollmentId(enrollment.getId());
        // 2.2 重置试学选课的状态、进度与学习时间
        enrollmentMapper.updateResetByIdAndPlanId(enrollment.getId(), LmsEnrollmentDO.PLAN_ID_PREVIEW);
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
        Map<Long, Integer> studentCountMap = new HashMap<>(); // key：课程编号；value：新增的学习人次
        userDeptMap.forEach((userId, deptId) -> planCourses.forEach(planCourse -> {
            LocalDateTime deadline = ObjUtil.defaultIfNull(planCourse.getDeadlineTime(), plan.getEndTime());
            LmsEnrollmentDO exists = existsMap.get(userId + "_" + planCourse.getCourseId());
            if (exists == null) {
                createList.add(new LmsEnrollmentDO().setUserId(userId).setDeptId(deptId).setCourseId(planCourse.getCourseId())
                        .setPlanId(plan.getId()).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus()).setDeadline(deadline));
                studentCountMap.merge(planCourse.getCourseId(), 1, Integer::sum);
            } else if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(exists.getStatus())) {
                int updateCount = enrollmentMapper.updateRejoinByIdAndWithdrawn(exists.getId(), getRejoinStatus(exists), deptId, deadline);
                if (updateCount > 0) {
                    studentCountMap.merge(planCourse.getCourseId(), 1, Integer::sum);
                }
            }
        }));
        if (CollUtil.isNotEmpty(createList)) {
            enrollmentMapper.insertBatch(createList);
        }

        // 3. 按课程增加学习人次
        studentCountMap.forEach(courseService::updateCourseStudentCountIncr);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawPlanEnrollments(Long planId, Long userId) {
        // 1. 查询学员的计划选课
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndPlanId(userId, planId);

        // 2. 逐条退课；已完成的选课不处理
        LocalDateTime now = LocalDateTime.now();
        Map<Long, Integer> studentCountMap = new HashMap<>(); // key：课程编号；value：减少的学习人次
        enrollments.forEach(enrollment -> {
            int updateCount = enrollmentMapper.updateWithdrawByIdAndUnfinished(enrollment.getId(), now);
            if (updateCount > 0) {
                studentCountMap.merge(enrollment.getCourseId(), 1, Integer::sum);
            }
        });

        // 3. 按课程减少学习人次
        // TODO @AI：支持批量么？如果支持，agents md 后续都调整下；
        studentCountMap.forEach(courseService::updateCourseStudentCountDecr);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void withdrawEnrollment(Long id) {
        // 1.1 校验存在
        LmsEnrollmentDO enrollment = validateEnrollmentExists(id);
        // 1.2 校验是自主选课
        if (ObjUtil.notEqual(enrollment.getPlanId(), LmsEnrollmentDO.PLAN_ID_NONE)) {
            throw exception(ENROLLMENT_PLAN_CANNOT_WITHDRAW);
        }

        // 2.1 退课
        int updateCount = enrollmentMapper.updateWithdrawByIdAndUnfinished(id, LocalDateTime.now());
        if (updateCount == 0) {
            throw exception(ENROLLMENT_CANNOT_WITHDRAW);
        }
        // 2.2 减少课程学习人次
        courseService.updateCourseStudentCountDecr(enrollment.getCourseId(), 1);
    }

    @Override
    public void updateEnrollmentListDeadlineByPlanIdAndCourseId(Long planId, Long courseId, LocalDateTime deadline) {
        enrollmentMapper.updateListDeadlineByPlanIdAndCourseIdAndUnfinished(planId, courseId, deadline);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer assignCourseUsers(LmsEnrollmentAssignReqVO reqVO) {
        // 1.1 校验课程存在且已发布
        Long courseId = reqVO.getCourseId();
        courseService.validateCourseList(Collections.singleton(courseId));
        // 1.2 校验学员存在且启用
        Set<Long> userIds = convertSet(reqVO.getUserIds(), Function.identity());
        adminUserApi.validateUserList(userIds);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);

        // 2. 查询已有的自主选课
        List<LmsEnrollmentDO> existsEnrollments = enrollmentMapper.selectListByCourseIdAndPlanIdAndUserIds(courseId,
                LmsEnrollmentDO.PLAN_ID_NONE, userIds);
        Map<Long, LmsEnrollmentDO> existsMap = convertMap(existsEnrollments, LmsEnrollmentDO::getUserId);

        // 3. 新增选课，已退课的原行复活，已有有效选课的跳过
        List<LmsEnrollmentDO> createList = new ArrayList<>();
        int rejoinCount = 0;
        for (Long userId : userIds) {
            AdminUserRespDTO user = userMap.get(userId);
            Long deptId = user == null ? 0L : ObjUtil.defaultIfNull(user.getDeptId(), 0L);
            LmsEnrollmentDO exists = existsMap.get(userId);
            if (exists == null) {
                createList.add(new LmsEnrollmentDO().setUserId(userId).setDeptId(deptId).setCourseId(courseId)
                        .setPlanId(LmsEnrollmentDO.PLAN_ID_NONE).setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                        .setDeadline(reqVO.getDeadline()));
            } else if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(exists.getStatus())) {
                int updateCount = enrollmentMapper.updateRejoinByIdAndWithdrawn(exists.getId(), getRejoinStatus(exists),
                        deptId, reqVO.getDeadline());
                if (updateCount > 0) {
                    rejoinCount++;
                }
            }
        }
        if (CollUtil.isNotEmpty(createList)) {
            enrollmentMapper.insertBatch(createList);
        }

        // 4. 增加课程学习人次
        int addedCount = createList.size() + rejoinCount;
        courseService.updateCourseStudentCountIncr(courseId, addedCount);
        return addedCount;
    }

    @Override
    public void updateEnrollmentDeadline(LmsEnrollmentUpdateDeadlineReqVO reqVO) {
        // 1. 校验存在；学员视角试学按不存在处理
        LmsEnrollmentDO enrollment = validateEnrollmentExists(reqVO.getId());
        if (LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }

        // 2. 更新截止时间；只允许未完成的选课
        int updateCount = enrollmentMapper.updateDeadlineByIdAndUnfinished(reqVO.getId(), reqVO.getDeadline());
        if (updateCount == 0) {
            throw exception(ENROLLMENT_CANNOT_UPDATE_DEADLINE);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer resetEnrollments(Collection<Long> ids) {
        // 1. 查询选课；已退课与学员视角试学的跳过
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectByIds(convertSet(ids, Function.identity()));
        enrollments = filterList(enrollments, enrollment -> enrollment.getPlanId() >= LmsEnrollmentDO.PLAN_ID_NONE
                && ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));

        // 2. 逐条删除课时与作业记录，并重置选课的状态、进度与学习时间
        int resetCount = 0;
        for (LmsEnrollmentDO enrollment : enrollments) {
            learnService.deleteLessonRecordsByEnrollmentId(enrollment.getId(), enrollment.getPlanId());
            resetCount += enrollmentMapper.updateResetByIdAndPlanId(enrollment.getId(), enrollment.getPlanId());
        }

        // 3. 重算计划学员的进度；同一学员同一计划只重算一次
        Map<String, LmsEnrollmentDO> planEnrollmentMap = convertMap(filterList(enrollments, enrollment -> enrollment.getPlanId() > 0),
                enrollment -> enrollment.getPlanId() + "_" + enrollment.getUserId(), Function.identity(), (first, second) -> first);
        planEnrollmentMap.values().forEach(this::recalculatePlanUser);
        return resetCount;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshEnrollmentProgressAfterReset(Long id) {
        // 1. 校验选课存在；已退课与学员视角试学的不处理
        LmsEnrollmentDO enrollment = enrollmentMapper.selectById(id);
        if (enrollment == null || LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())
                || LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            return;
        }

        // 2.1 没有剩余的课时记录时，恢复为未学习
        List<LmsLessonRecordDO> records = learnService.getLessonRecordListByEnrollmentId(id);
        if (CollUtil.isEmpty(records)) {
            enrollmentMapper.updateResetByIdAndPlanId(id, enrollment.getPlanId());
            recalculatePlanUser(enrollment);
            return;
        }
        // 2.2 汇总已发布课时的学习记录；草稿课时不计入进度
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(enrollment.getCourseId());
        Set<Long> lessonIds = convertSet(lessons, LmsCourseLessonDO::getId);
        records = filterList(records, record -> lessonIds.contains(record.getLessonId()));
        int finishedCount = filterList(records, record -> Boolean.TRUE.equals(record.getFinished())).size();
        boolean oldFinished = LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus());
        boolean finished = !lessonIds.isEmpty() && finishedCount >= lessonIds.size();

        // 3. 更新选课；仍全部完成时保留原完成时间，否则回退为学习中并清空完成时间
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setId(id).setFinishedLessonCount(finishedCount)
                .setEffectiveDuration(records.stream().mapToInt(record -> ObjUtil.defaultIfNull(record.getEffectiveDuration(), 0)).sum())
                .setProgress(finished ? NumberUtils.ONE_HUNDRED : getPercent(finishedCount, lessonIds.size()));
        if (finished) {
            updateObj.setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus())
                    .setFinishTime(ObjUtil.defaultIfNull(enrollment.getFinishTime(), LocalDateTime.now()));
        } else {
            updateObj.setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus());
        }
        enrollmentMapper.updateAfterResetById(updateObj);

        // 4. 同事务联动学分、证书与培训计划；重复调用不重复入账与发证
        if (finished && !oldFinished) {
            settleFinishedEnrollment(enrollment);
        } else {
            recalculatePlanUser(enrollment);
        }
    }

    @Override
    public void acknowledgeEnrollment(Long id, Long userId) {
        // 1.1 校验存在、归属本人且未退课；他人的选课与学员视角试学按不存在处理
        LmsEnrollmentDO enrollment = validateEnrollmentExists(id);
        if (ObjUtil.notEqual(enrollment.getUserId(), userId)
                || LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        // 1.2 校验课程开启合规承诺，且已完成全部课时
        LmsCourseDO course = courseService.getCourse(enrollment.getCourseId());
        boolean allowed = course != null && Boolean.TRUE.equals(course.getRequireAcknowledgement())
                && LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus());
        if (!allowed) {
            throw exception(ENROLLMENT_ACKNOWLEDGE_NOT_ALLOWED);
        }
        // 1.3 已确认时，直接幂等返回
        if (enrollment.getAcknowledgeTime() != null) {
            return;
        }

        // 2. 记录合规承诺确认时间
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(id).setAcknowledgeTime(LocalDateTime.now()));
    }

    @Override
    public void signOffEnrollment(Long id, Long operatorUserId) {
        // 1.1 校验存在且未退课；学员视角试学按不存在处理
        LmsEnrollmentDO enrollment = validateEnrollmentExists(id);
        if (LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        // 1.2 校验课程开启讲师签字核验，且已完成全部课时
        LmsCourseDO course = courseService.getCourse(enrollment.getCourseId());
        boolean allowed = course != null && Boolean.TRUE.equals(course.getRequireSignOff())
                && LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus());
        if (!allowed) {
            throw exception(ENROLLMENT_SIGN_OFF_NOT_ALLOWED);
        }
        // 1.3 课程同时开启合规承诺时，需学员先完成确认
        if (Boolean.TRUE.equals(course.getRequireAcknowledgement()) && enrollment.getAcknowledgeTime() == null) {
            throw exception(ENROLLMENT_SIGN_OFF_WAIT_ACKNOWLEDGE);
        }
        // 1.4 已核验时，直接幂等返回
        if (enrollment.getSignOffTime() != null) {
            return;
        }

        // 2. 记录签字核验人与核验时间
        enrollmentMapper.updateById(new LmsEnrollmentDO().setId(id).setSignOffUserId(operatorUserId)
                .setSignOffTime(LocalDateTime.now()));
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
    public LmsEnrollmentDO updateEnrollmentLastStudy(LmsEnrollmentDO enrollment, Long lastLessonId) {
        // 1. 更新选课；首次学习时，从未开始变为学习中，否则不更新状态，避免覆盖并发修改的状态
        LocalDateTime now = LocalDateTime.now();
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setId(enrollment.getId()).setLastLessonId(lastLessonId)
                .setLastStudyTime(now);
        if (LmsEnrollmentStatusEnum.NOT_STARTED.getStatus().equals(enrollment.getStatus())) {
            updateObj.setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus());
        }
        if (enrollment.getStartTime() == null) {
            updateObj.setStartTime(now);
        }
        enrollmentMapper.updateById(updateObj);

        // 2. 返回更新后的选课
        enrollment.setLastLessonId(lastLessonId).setLastStudyTime(now)
                .setStartTime(ObjUtil.defaultIfNull(updateObj.getStartTime(), enrollment.getStartTime()))
                .setStatus(ObjUtil.defaultIfNull(updateObj.getStatus(), enrollment.getStatus()));
        return enrollment;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LmsEnrollmentDO refreshEnrollmentProgress(Long id, Long lastLessonId) {
        // 1. 校验选课存在；已退课的不再刷新
        LmsEnrollmentDO enrollment = validateEnrollmentExists(id);
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            return enrollment;
        }

        // 2. 汇总已发布课时的学习记录；草稿课时不计入进度，已完课的不因新增课时回退
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(enrollment.getCourseId());
        Set<Long> lessonIds = convertSet(lessons, LmsCourseLessonDO::getId);
        List<LmsLessonRecordDO> records = learnService.getLessonRecordListByEnrollmentId(id);
        records = filterList(records, record -> lessonIds.contains(record.getLessonId()));
        int finishedCount = filterList(records, record -> Boolean.TRUE.equals(record.getFinished())).size();
        boolean oldFinished = LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus());
        boolean finished = oldFinished || (!lessonIds.isEmpty() && finishedCount >= lessonIds.size());

        // 3.1 更新选课；状态与学习时间没有变化时不更新，避免覆盖并发修改的内容
        LocalDateTime now = LocalDateTime.now();
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setId(id).setFinishedLessonCount(finishedCount)
                .setEffectiveDuration(records.stream().mapToInt(record -> ObjUtil.defaultIfNull(record.getEffectiveDuration(), 0)).sum())
                .setProgress(finished ? NumberUtils.ONE_HUNDRED : getPercent(finishedCount, lessonIds.size()));
        if (finished && !oldFinished) {
            updateObj.setStatus(LmsEnrollmentStatusEnum.FINISHED.getStatus()).setFinishTime(now);
        } else if (LmsEnrollmentStatusEnum.NOT_STARTED.getStatus().equals(enrollment.getStatus())
                && (CollUtil.isNotEmpty(records) || lastLessonId != null)) {
            updateObj.setStatus(LmsEnrollmentStatusEnum.LEARNING.getStatus());
        }
        if (lastLessonId != null) {
            updateObj.setLastLessonId(lastLessonId).setLastStudyTime(now);
            if (enrollment.getStartTime() == null) {
                updateObj.setStartTime(now);
            }
        }
        enrollmentMapper.updateById(updateObj);
        // 3.2 同步到返回的选课
        int oldFinishedCount = ObjUtil.defaultIfNull(enrollment.getFinishedLessonCount(), 0);
        enrollment.setFinishedLessonCount(finishedCount).setEffectiveDuration(updateObj.getEffectiveDuration())
                .setProgress(updateObj.getProgress())
                .setStatus(ObjUtil.defaultIfNull(updateObj.getStatus(), enrollment.getStatus()))
                .setFinishTime(ObjUtil.defaultIfNull(updateObj.getFinishTime(), enrollment.getFinishTime()))
                .setLastLessonId(ObjUtil.defaultIfNull(updateObj.getLastLessonId(), enrollment.getLastLessonId()))
                .setLastStudyTime(ObjUtil.defaultIfNull(updateObj.getLastStudyTime(), enrollment.getLastStudyTime()))
                .setStartTime(ObjUtil.defaultIfNull(updateObj.getStartTime(), enrollment.getStartTime()));

        // 4. 同事务联动学分、证书与培训计划；学员视角试学不入账学分、不颁发证书
        if (LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            return enrollment;
        }
        if (finished && !oldFinished) {
            settleFinishedEnrollment(enrollment);
        } else if (finishedCount != oldFinishedCount) {
            recalculatePlanUser(enrollment);
        }
        return enrollment;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED) // 每条选课使用独立事务，单条失败不影响其他选课
    public void refreshEnrollmentListProgressByCourseId(Long courseId) {
        Long minId = 0L;
        for (int i = 0; i < Short.MAX_VALUE; i++) {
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
                break;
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
     * 重算选课所属计划的学员结业情况；自主选课与学员视角试学不处理
     *
     * @param enrollment 选课
     */
    private void recalculatePlanUser(LmsEnrollmentDO enrollment) {
        if (enrollment.getPlanId() <= 0) {
            return;
        }
        planUserService.recalculatePlanUser(enrollment.getPlanId(), enrollment.getUserId());
    }

    @Override
    public LmsEnrollmentDO getEnrollment(Long id) {
        return enrollmentMapper.selectById(id);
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
    public Map<Long, Long> getActiveEnrollmentIdMap(Long userId, Collection<Long> courseIds) {
        if (CollUtil.isEmpty(courseIds)) {
            return Collections.emptyMap();
        }
        // 1. 查询有效选课，不包含已退课
        List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdAndCourseIds(userId, courseIds);
        List<LmsEnrollmentDO> activeEnrollments = filterList(enrollments,
                enrollment -> ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
        // 2. 按课程归并；同一课程有多条选课时，优先取自主选课
        Map<Long, LmsEnrollmentDO> enrollmentMap = convertMap(activeEnrollments, LmsEnrollmentDO::getCourseId, Function.identity(),
                (first, second) -> LmsEnrollmentDO.PLAN_ID_NONE.equals(second.getPlanId()) ? second : first);
        return convertMap(enrollmentMap.values(), LmsEnrollmentDO::getCourseId, LmsEnrollmentDO::getId);
    }

    @Override
    public List<LmsEnrollmentDO> getEnrollmentListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return enrollmentMapper.selectListByPlanIdAndUserIds(planId, userIds);
    }

    @Override
    public List<LmsEnrollmentDO> getEnrollmentListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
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
    public LmsEnrollmentMatrixRespBO getEnrollmentMatrixPage(LmsEnrollmentMatrixPageReqVO pageReqVO) {
        // 1.1 查询符合条件的学员；按部门、编号排序，保证分页稳定
        List<AdminUserRespDTO> users = getMatrixUserList(pageReqVO.getDeptId(), pageReqVO.getNickname());
        users.sort(Comparator.comparing(AdminUserRespDTO::getDeptId, Comparator.nullsLast(Comparator.<Long>naturalOrder()))
                .thenComparing(AdminUserRespDTO::getId));
        // 1.2 在内存中分页
        List<AdminUserRespDTO> pageUsers = users;
        if (ObjUtil.notEqual(pageReqVO.getPageSize(), PageParam.PAGE_SIZE_NONE)) {
            int start = PageUtils.getStart(pageReqVO);
            pageUsers = CollUtil.sub(users, start, start + pageReqVO.getPageSize());
        }
        // 1.3 查询展示的课程
        List<LmsCourseDO> courses = getMatrixCourseList(pageReqVO.getCourseIds());

        // 2. 一次查询当前页学员的选课；同一学员同一课程有多条选课时，取进度最优的一条
        Map<Long, Map<Long, LmsEnrollmentDO>> enrollmentMap = new HashMap<>(); // key：学员用户编号；value：选课 Map，key 为课程编号
        if (CollUtil.isNotEmpty(pageUsers) && CollUtil.isNotEmpty(courses)) {
            List<LmsEnrollmentDO> enrollments = enrollmentMapper.selectListByUserIdsAndCourseIds(
                    convertSet(pageUsers, AdminUserRespDTO::getId), convertSet(courses, LmsCourseDO::getId));
            enrollments.forEach(enrollment -> enrollmentMap.computeIfAbsent(enrollment.getUserId(), key -> new HashMap<>())
                    .merge(enrollment.getCourseId(), enrollment, BinaryOperator.maxBy(MATRIX_ENROLLMENT_COMPARATOR)));
        }

        // 3. 拼接学员行
        List<LmsEnrollmentMatrixRespBO.Row> rows = convertList(pageUsers, user -> buildMatrixRow(user,
                enrollmentMap.getOrDefault(user.getId(), Collections.emptyMap())));
        return new LmsEnrollmentMatrixRespBO().setCourses(courses).setList(rows).setTotal((long) users.size());
    }

    /**
     * 获得学习进度矩阵的学员列表，只包含启用的学员
     *
     * @param deptId   部门编号，包含子部门；为空时不按部门过滤
     * @param nickname 学员昵称，模糊匹配；为空时不按昵称过滤
     * @return 学员列表，可修改
     */
    private List<AdminUserRespDTO> getMatrixUserList(Long deptId, String nickname) {
        // 情况一：按部门过滤，包含子部门；传入昵称时再按昵称过滤
        if (deptId != null) {
            Set<Long> deptIds = convertSet(deptApi.getChildDeptList(deptId), DeptRespDTO::getId);
            deptIds.add(deptId);
            return filterList(adminUserApi.getUserListByDeptIds(deptIds),
                    user -> CommonStatusEnum.isEnable(user.getStatus())
                            && (StrUtil.isBlank(nickname) || StrUtil.containsIgnoreCase(user.getNickname(), nickname)));
        }
        // 情况二：只按昵称过滤
        if (StrUtil.isNotBlank(nickname)) {
            return filterList(adminUserApi.getUserListByNickname(nickname),
                    user -> CommonStatusEnum.isEnable(user.getStatus()));
        }
        // 情况三：不过滤，查询全部启用的学员
        return new ArrayList<>(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    /**
     * 获得学习进度矩阵展示的课程列表
     *
     * @param courseIds 指定的课程编号列表；为空时取热门的已发布课程
     * @return 课程列表；指定课程时按请求顺序排列，并去重、截取前 {@link #MATRIX_MAX_COURSE_COUNT} 门、过滤不存在的课程
     */
    private List<LmsCourseDO> getMatrixCourseList(List<Long> courseIds) {
        if (CollUtil.isEmpty(courseIds)) {
            return courseService.getPublishedCourseList(MATRIX_DEFAULT_COURSE_COUNT);
        }
        List<Long> ids = CollUtil.sub(CollUtil.distinct(courseIds), 0, MATRIX_MAX_COURSE_COUNT);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(ids);
        return convertList(ids, courseMap::get);
    }

    /**
     * 构建学习进度矩阵的学员行，汇总已选课程数、已完成课程数与平均进度
     *
     * @param user          学员
     * @param enrollmentMap 学员的选课 Map，KEY 为课程编号
     * @return 学员行
     */
    private static LmsEnrollmentMatrixRespBO.Row buildMatrixRow(AdminUserRespDTO user, Map<Long, LmsEnrollmentDO> enrollmentMap) {
        int finishedCount = filterList(enrollmentMap.values(),
                enrollment -> LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus())).size();
        BigDecimal totalProgress = enrollmentMap.values().stream()
                .map(enrollment -> ObjUtil.defaultIfNull(enrollment.getProgress(), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal avgProgress = enrollmentMap.isEmpty() ? BigDecimal.ZERO
                : totalProgress.divide(BigDecimal.valueOf(enrollmentMap.size()), 2, RoundingMode.DOWN);
        return new LmsEnrollmentMatrixRespBO.Row().setUserId(user.getId()).setNickname(user.getNickname())
                .setDeptId(user.getDeptId()).setEnrolledCourseCount(enrollmentMap.size())
                .setFinishedCourseCount(finishedCount).setAvgProgress(avgProgress).setEnrollmentMap(enrollmentMap);
    }

    @Override
    public PageResult<LmsEnrollmentDO> getMyEnrollmentPage(LmsPortalMyCoursePageReqVO pageReqVO, Long userId) {
        // 1. 按课程名称过滤课程
        Set<Long> courseIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getName())) {
            List<LmsCourseDO> courses = courseService.getCourseListByName(pageReqVO.getName());
            courseIds = convertSet(courses, LmsCourseDO::getId);
            if (courseIds.isEmpty()) {
                return PageResult.empty();
            }
        }

        // 2. 查询本人选课
        return enrollmentMapper.selectPageByUserIdAndCourseIds(pageReqVO, userId, courseIds);
    }

    @Override
    public LmsEnrollmentUserSummaryRespBO getEnrollmentUserSummary(Long userId) {
        return enrollmentMapper.selectUserSummaryByUserId(userId);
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

    @Override
    public List<LmsEnrollmentUserRankRespBO> getTopDurationUserList(int limit) {
        return enrollmentMapper.selectTopDurationGroupByUserId(limit);
    }

    @Override
    public List<LmsEnrollmentDO> getActiveUnfinishedListByUserId(Long userId, int limit) {
        return enrollmentMapper.selectUnfinishedListByUserId(userId, limit);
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
