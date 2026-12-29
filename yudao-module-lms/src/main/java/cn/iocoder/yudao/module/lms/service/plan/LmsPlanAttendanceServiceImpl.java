package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalSignInReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendancePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingAttendanceUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingReplayUpdateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanAttendanceMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsAttendanceStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsSignTypeEnum;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 培训计划签到 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsPlanAttendanceServiceImpl implements LmsPlanAttendanceService {

    /**
     * 计入考勤名单的学员状态
     */
    // TODO @AI：这个应该放到枚举类里 status enum
    private static final List<Integer> ATTENDANCE_USER_STATUSES = Arrays.asList(LmsPlanUserStatusEnum.TRAINING.getStatus(),
            LmsPlanUserStatusEnum.PASSED.getStatus(), LmsPlanUserStatusEnum.FAILED.getStatus());

    @Resource
    private LmsPlanAttendanceMapper attendanceMapper;

    @Resource
    private LmsSignTokenRedisDAO signTokenRedisDAO;

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsTeachingPermissionService teachingPermissionService;

    @Override
    public PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(Long userId, LmsTeachingSchedulePageReqVO pageReqVO) {
        Set<Long> lecturerIds = teachingPermissionService.getLecturerIds(userId, pageReqVO.getQueryAll());
        return scheduleService.getTeachingSchedulePage(pageReqVO, lecturerIds);
    }

    @Override
    public String createSignToken(Long userId, Long scheduleId) {
        // 1. 校验场次归属，且可签到
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(userId, scheduleId);
        validateScheduleForSignIn(schedule);

        // 2. 写入令牌，覆盖旧令牌
        String code = RandomUtil.randomNumbers(6);
        signTokenRedisDAO.set(scheduleId, code);
        return code;
    }

    @VisibleForTesting
    LmsPlanScheduleDO validateScheduleForTeaching(Long userId, Long scheduleId) {
        LmsPlanScheduleDO schedule = scheduleService.validateScheduleExists(scheduleId);
        teachingPermissionService.validateScheduleOwner(userId, schedule);
        return schedule;
    }

    @VisibleForTesting
    void validateScheduleForSignIn(LmsPlanScheduleDO schedule) {
        validateScheduleNotCancelled(schedule);
        LmsPlanDO plan = planService.getPlan(schedule.getPlanId());
        if (plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
        if (!isSignInOpen(schedule)) {
            throw exception(ATTENDANCE_SIGN_NOT_OPEN);
        }
    }

    @VisibleForTesting
    static void validateScheduleNotCancelled(LmsPlanScheduleDO schedule) {
        if (LmsPlanScheduleStatusEnum.CANCELLED.getStatus().equals(schedule.getStatus())) {
            throw exception(SCHEDULE_CANCELLED);
        }
    }

    @Override
    public boolean isSignInOpen(LmsPlanScheduleDO schedule) {
        LocalDateTime now = LocalDateTime.now();
        return LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus())
                && !now.isBefore(LmsPlanScheduleServiceImpl.getSignInStartTime(schedule))
                && !now.isAfter(LmsPlanScheduleServiceImpl.getSignInEndTime(schedule));
    }

    @Override
    public PageResult<LmsPlanUserDO> getAttendancePage(Long userId, LmsTeachingAttendancePageReqVO pageReqVO) {
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(userId, pageReqVO.getScheduleId());
        return planUserService.getAttendancePlanUserPage(pageReqVO, schedule.getPlanId(), schedule.getId(),
                pageReqVO.getStatus(), ATTENDANCE_USER_STATUSES);
    }

    @Override
    public Map<Long, LmsPlanAttendanceDO> getAttendanceMap(Long scheduleId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        List<LmsPlanAttendanceDO> attendances = attendanceMapper.selectListByScheduleIdAndUserIds(scheduleId, userIds);
        return convertMap(attendances, LmsPlanAttendanceDO::getUserId);
    }

    @Override
    public Map<Long, LmsPlanAttendanceDO> getAttendanceMapByUserId(Long userId, Collection<Long> planIds) {
        if (CollUtil.isEmpty(planIds)) {
            return Collections.emptyMap();
        }
        List<LmsPlanAttendanceDO> attendances = attendanceMapper.selectListByUserIdAndPlanIds(userId, planIds);
        return convertMap(attendances, LmsPlanAttendanceDO::getScheduleId);
    }

    @Override
    public List<LmsPlanAttendanceDO> getAttendanceListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        return CollUtil.isEmpty(userIds) ? Collections.emptyList()
                : attendanceMapper.selectListByPlanIdAndUserIds(planId, userIds);
    }

    @Override
    public Long getAttendanceCountByScheduleId(Long scheduleId) {
        return attendanceMapper.selectCountByScheduleId(scheduleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updateAttendance(Long userId, LmsTeachingAttendanceUpdateReqVO updateReqVO) {
        // 1. 校验场次归属且未取消
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(userId, updateReqVO.getScheduleId());
        validateScheduleNotCancelled(schedule);

        // 2. 逐个修改学员考勤；去重并按用户编号排序，保证加锁顺序一致，避免并发修改时死锁
        new TreeSet<>(updateReqVO.getUserIds()).forEach(studentId -> updateAttendance0(schedule, studentId, updateReqVO));
    }

    private void updateAttendance0(LmsPlanScheduleDO schedule, Long studentId, LmsTeachingAttendanceUpdateReqVO updateReqVO) {
        // 1. 锁定学员并校验在班；锁定后再查询考勤，避免与自助签到并发时重复插入
        LmsPlanUserDO planUser = planUserService.getPlanUserForUpdate(schedule.getPlanId(), studentId);
        if (planUser == null || !ATTENDANCE_USER_STATUSES.contains(planUser.getStatus())) {
            throw exception(ATTENDANCE_USER_NOT_IN_PLAN);
        }

        // 2. 保存考勤；达标时补上签到时间
        LmsPlanAttendanceDO exists = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), studentId);
        LmsPlanAttendanceDO attendance = new LmsPlanAttendanceDO().setStatus(updateReqVO.getStatus())
                .setSignType(LmsSignTypeEnum.MANUAL.getType()).setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark()));
        if (LmsAttendanceStatusEnum.isPassed(updateReqVO.getStatus()) && (exists == null || exists.getSignInTime() == null)) {
            attendance.setSignInTime(LocalDateTime.now());
        }
        saveAttendance(schedule, planUser, exists, attendance);

        // 3. 重算结业
        planUserService.recalculatePlanUser(schedule.getPlanId(), studentId);
    }

    private void saveAttendance(LmsPlanScheduleDO schedule, LmsPlanUserDO planUser, LmsPlanAttendanceDO exists,
                                LmsPlanAttendanceDO attendance) {
        if (exists != null) {
            attendanceMapper.updateById(attendance.setId(exists.getId()));
            return;
        }
        attendanceMapper.insert(attendance.setPlanId(schedule.getPlanId()).setScheduleId(schedule.getId())
                .setUserId(planUser.getUserId()).setDeptId(planUser.getDeptId()));
    }

    private static Integer getSignInStatus(LmsPlanScheduleDO schedule, LocalDateTime signInTime) {
        LocalDateTime lateTime = schedule.getStartTime().plusMinutes(ObjUtil.defaultIfNull(schedule.getLateMinutes(), 0));
        return signInTime.isAfter(lateTime) ? LmsAttendanceStatusEnum.LATE.getStatus() : LmsAttendanceStatusEnum.NORMAL.getStatus();
    }

    @Override
    public void updateReplay(Long userId, LmsTeachingReplayUpdateReqVO updateReqVO) {
        // 1. 校验场次归属与地址
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(userId, updateReqVO.getScheduleId());
        String replayUrl = StrUtil.nullToEmpty(updateReqVO.getReplayUrl());
        if (StrUtil.isNotEmpty(replayUrl) && !StrUtil.startWithAnyIgnoreCase(replayUrl, "http://", "https://")) {
            throw exception(LESSON_LINK_INVALID);
        }

        // 2. 只更新回放地址
        scheduleService.updateScheduleReplayUrl(schedule.getId(), replayUrl);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void signIn(Long userId, LmsPortalSignInReqVO signInReqVO) {
        // 1.1 锁定学员并校验在训；锁定后再查询考勤，避免并发签到时重复插入
        LmsPlanScheduleDO schedule = scheduleService.validateScheduleExists(signInReqVO.getScheduleId());
        LmsPlanUserDO planUser = planUserService.getPlanUserForUpdate(schedule.getPlanId(), userId);
        if (planUser == null || ObjUtil.notEqual(planUser.getStatus(), LmsPlanUserStatusEnum.TRAINING.getStatus())) {
            throw exception(ATTENDANCE_USER_NOT_IN_PLAN);
        }
        // 1.2 校验在签到时间内，且未签到
        validateScheduleForSignIn(schedule);
        LmsPlanAttendanceDO exists = attendanceMapper.selectByScheduleIdAndUserId(schedule.getId(), userId);
        if (exists != null && exists.getSignInTime() != null) {
            throw exception(ATTENDANCE_ALREADY_SIGNED);
        }
        // 1.3 校验口令；尝试次数由 Controller 的 @RateLimiter 限制
        validateSignCode(signInReqVO);

        // 2. 保存签到；已有请假、缺勤等没有签到时间的人工记录时，更新该记录
        LocalDateTime now = LocalDateTime.now();
        LmsPlanAttendanceDO attendance = new LmsPlanAttendanceDO().setStatus(getSignInStatus(schedule, now))
                .setSignInTime(now).setSignType(LmsSignTypeEnum.SELF.getType());
        saveAttendance(schedule, planUser, exists, attendance);

        // 3. 重算结业
        planUserService.recalculatePlanUser(schedule.getPlanId(), userId);
    }

    @VisibleForTesting
    void validateSignCode(LmsPortalSignInReqVO signInReqVO) {
        String code = signTokenRedisDAO.get(signInReqVO.getScheduleId());
        if (code == null || ObjUtil.notEqual(code, signInReqVO.getCode())) {
            throw exception(ATTENDANCE_SIGN_CODE_INVALID);
        }
    }

}
