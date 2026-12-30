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
import cn.iocoder.yudao.module.lms.service.plan.bo.LmsSignTokenRespBO;
import cn.iocoder.yudao.module.lms.util.LmsPlanScheduleUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
    public PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(LmsTeachingSchedulePageReqVO pageReqVO, Long userId) {
        // 查看全部时均为 null，不限制；否则匹配本人讲师的场次，或本人作为协作者/助教的计划的场次
        Set<Long> lecturerIds = teachingPermissionService.getLecturerIds(pageReqVO.getQueryAll(), userId);
        Set<Long> assistantPlanIds = lecturerIds != null ? teachingPermissionService.getAssistantPlanIds(false, userId) : null;
        return scheduleService.getTeachingSchedulePage(pageReqVO, lecturerIds, assistantPlanIds);
    }

    @Override
    public LmsSignTokenRespBO createSignToken(Long scheduleId, Long userId) {
        // 1. 校验场次归属，且可签到
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(scheduleId, userId);
        validateScheduleForSignIn(schedule);

        // 2. 写入令牌，覆盖旧令牌
        String code = RandomUtil.randomNumbers(6);
        LocalDateTime expireTime = LocalDateTime.now().plus(LmsSignTokenRedisDAO.TOKEN_TIMEOUT);
        signTokenRedisDAO.set(scheduleId, code);
        return new LmsSignTokenRespBO(code, expireTime);
    }

    @VisibleForTesting
    LmsPlanScheduleDO validateScheduleForTeaching(Long scheduleId, Long userId) {
        LmsPlanScheduleDO schedule = scheduleService.validateScheduleExists(scheduleId);
        teachingPermissionService.validateScheduleOwner(schedule, userId);
        return schedule;
    }

    @VisibleForTesting
    void validateScheduleForSignIn(LmsPlanScheduleDO schedule) {
        // 1. 校验场次未取消，且计划进行中
        validateScheduleNotCancelled(schedule);
        LmsPlanDO plan = planService.getPlan(schedule.getPlanId());
        if (plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
        // 2. 校验在签到时间内
        if (!LmsPlanScheduleUtils.isSignInOpen(schedule)) {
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
    public PageResult<LmsPlanUserDO> getAttendancePage(LmsTeachingAttendancePageReqVO pageReqVO, Long userId) {
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(pageReqVO.getScheduleId(), userId);
        return planUserService.getAttendancePlanUserPage(pageReqVO, schedule.getPlanId(), schedule.getId(),
                pageReqVO.getStatus(), LmsPlanUserStatusEnum.ACTIVE_STATUSES);
    }

    @Override
    public List<LmsPlanAttendanceDO> getAttendanceListByScheduleIdAndUserIds(Long scheduleId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return attendanceMapper.selectListByScheduleIdAndUserIds(scheduleId, userIds);
    }

    @Override
    public List<LmsPlanAttendanceDO> getAttendanceListByUserId(Long userId, Collection<Long> planIds) {
        if (CollUtil.isEmpty(planIds)) {
            return Collections.emptyList();
        }
        return attendanceMapper.selectListByUserIdAndPlanIds(userId, planIds);
    }

    @Override
    public List<LmsPlanAttendanceDO> getAttendanceListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return attendanceMapper.selectListByPlanIdAndUserIds(planId, userIds);
    }

    @Override
    public Long getAttendanceCountByScheduleId(Long scheduleId) {
        return attendanceMapper.selectCountByScheduleId(scheduleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAttendance(LmsTeachingAttendanceUpdateReqVO updateReqVO, Long userId) {
        // 1.1 校验场次归属且未取消
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(updateReqVO.getScheduleId(), userId);
        validateScheduleNotCancelled(schedule);
        // 1.2 校验学员都在班
        List<LmsPlanUserDO> planUsers = planUserService.getPlanUserListByPlanIdAndUserIds(schedule.getPlanId(), updateReqVO.getUserIds());
        Map<Long, LmsPlanUserDO> planUserMap = convertMap(planUsers, LmsPlanUserDO::getUserId);
        updateReqVO.getUserIds().forEach(studentId -> {
            LmsPlanUserDO planUser = planUserMap.get(studentId);
            if (planUser == null || !LmsPlanUserStatusEnum.ACTIVE_STATUSES.contains(planUser.getStatus())) {
                throw exception(ATTENDANCE_USER_NOT_IN_PLAN);
            }
        });

        // 2. 逐个修改学员考勤
        List<LmsPlanAttendanceDO> attendances = attendanceMapper.selectListByScheduleIdAndUserIds(schedule.getId(), updateReqVO.getUserIds());
        Map<Long, LmsPlanAttendanceDO> attendanceMap = convertMap(attendances, LmsPlanAttendanceDO::getUserId);
        updateReqVO.getUserIds().forEach(studentId -> {
            LmsPlanAttendanceDO attendance = updateAttendance0(schedule, planUserMap.get(studentId), attendanceMap.get(studentId), updateReqVO);
            attendanceMap.putIfAbsent(studentId, attendance); // 编号重复时更新刚新增的考勤，不重复新增
        });
    }

    /**
     * 修改单个学员的考勤，并重算结业
     *
     * @param schedule    排课
     * @param planUser    计划学员
     * @param exists      已有的考勤记录，允许为空
     * @param updateReqVO 考勤信息
     * @return 保存的考勤记录
     */
    private LmsPlanAttendanceDO updateAttendance0(LmsPlanScheduleDO schedule, LmsPlanUserDO planUser, LmsPlanAttendanceDO exists,
                                                  LmsTeachingAttendanceUpdateReqVO updateReqVO) {
        // 1. 保存考勤；达标时补上签到时间
        LmsPlanAttendanceDO attendance = new LmsPlanAttendanceDO().setStatus(updateReqVO.getStatus())
                .setSignType(LmsSignTypeEnum.MANUAL.getType()).setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark()));
        if (LmsAttendanceStatusEnum.isPassed(updateReqVO.getStatus()) && (exists == null || exists.getSignInTime() == null)) {
            attendance.setSignInTime(LocalDateTime.now());
        }
        saveAttendance(schedule, planUser, exists, attendance);

        // 2. 重算结业
        planUserService.recalculatePlanUser(schedule.getPlanId(), planUser.getUserId());
        return attendance;
    }

    /**
     * 保存考勤：已有记录时更新，否则新增
     *
     * @param schedule   排课
     * @param planUser   计划学员
     * @param exists     已有的考勤记录，允许为空
     * @param attendance 本次的考勤信息
     */
    private void saveAttendance(LmsPlanScheduleDO schedule, LmsPlanUserDO planUser, LmsPlanAttendanceDO exists,
                                LmsPlanAttendanceDO attendance) {
        // 情况一：已有记录，更新
        if (exists != null) {
            attendance.setId(exists.getId());
            attendanceMapper.updateById(attendance);
            return;
        }

        // 情况二：没有记录，新增
        attendance.setPlanId(schedule.getPlanId()).setScheduleId(schedule.getId())
                .setUserId(planUser.getUserId()).setDeptId(planUser.getDeptId());
        attendanceMapper.insert(attendance);
    }

    /**
     * 计算自助签到的考勤状态；超过开始时间加迟到宽限的为迟到
     *
     * @param schedule   排课
     * @param signInTime 签到时间
     * @return 考勤状态
     */
    private static Integer getSignInStatus(LmsPlanScheduleDO schedule, LocalDateTime signInTime) {
        LocalDateTime lateTime = schedule.getStartTime().plusMinutes(ObjUtil.defaultIfNull(schedule.getLateMinutes(), 0));
        return signInTime.isAfter(lateTime) ? LmsAttendanceStatusEnum.LATE.getStatus() : LmsAttendanceStatusEnum.NORMAL.getStatus();
    }

    @Override
    public void updateReplay(LmsTeachingReplayUpdateReqVO updateReqVO, Long userId) {
        // 1. 校验场次归属
        LmsPlanScheduleDO schedule = validateScheduleForTeaching(updateReqVO.getScheduleId(), userId);

        // 2. 只更新回放地址
        scheduleService.updateScheduleReplayUrl(schedule.getId(), StrUtil.nullToEmpty(updateReqVO.getReplayUrl()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void signIn(LmsPortalSignInReqVO signInReqVO, Long userId) {
        // 1.1 校验排课存在，且学员在训
        LmsPlanScheduleDO schedule = scheduleService.validateScheduleExists(signInReqVO.getScheduleId());
        LmsPlanUserDO planUser = planUserService.getPlanUserByPlanIdAndUserId(schedule.getPlanId(), userId);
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

    @Override
    public boolean isSignInAllowed(LmsPlanDO plan, LmsPlanUserDO planUser, LmsPlanScheduleDO schedule,
                                   LmsPlanAttendanceDO attendance) {
        // 1. 计划进行中，且学员在训
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())
                || ObjUtil.notEqual(planUser.getStatus(), LmsPlanUserStatusEnum.TRAINING.getStatus())) {
            return false;
        }
        // 2. 未签到，且在签到时间内
        return (attendance == null || attendance.getSignInTime() == null)
                && LmsPlanScheduleUtils.isSignInOpen(schedule);
    }

}
