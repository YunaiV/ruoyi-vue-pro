package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.redis.plan.LmsSignTokenRedisDAO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 培训计划排课 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsPlanScheduleServiceImpl implements LmsPlanScheduleService {

    @Resource
    private LmsPlanScheduleMapper scheduleMapper;

    @Resource
    private LmsSignTokenRedisDAO signTokenRedisDAO;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanAttendanceService attendanceService;
    @Resource
    private LmsLecturerService lecturerService;

    @Override
    public Long createSchedule(LmsPlanScheduleSaveReqVO createReqVO) {
        // 1. 校验计划、时间、课程与讲师
        validatePlanEditable(createReqVO.getPlanId());
        LmsPlanScheduleDO schedule = buildSchedule(createReqVO).setId(null)
                .setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        validateScheduleForSave(schedule);

        // 2. 插入排课
        scheduleMapper.insert(schedule);
        return schedule.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤重算
    public void updateSchedule(LmsPlanScheduleSaveReqVO updateReqVO) {
        // 1.1 校验排课存在且未取消
        LmsPlanScheduleDO old = validateScheduleNormal(updateReqVO.getId());
        if (ObjUtil.notEqual(old.getPlanId(), updateReqVO.getPlanId())) {
            throw exception(SCHEDULE_NOT_EXISTS);
        }
        // 1.2 校验计划、时间、课程与讲师
        validatePlanEditable(old.getPlanId());
        LmsPlanScheduleDO schedule = buildSchedule(updateReqVO);
        validateScheduleForSave(schedule);

        // 2. 更新排课
        if (scheduleMapper.updateByIdAndSignInTime(schedule, updateReqVO.getSignInStartTime(), updateReqVO.getSignInEndTime()) == 0) {
            throw exception(SCHEDULE_CANCELLED);
        }

        // 3. 必到变化时，重算结业
        if (ObjUtil.notEqual(old.getRequired(), updateReqVO.getRequired())) {
            planUserService.recalculatePlan(old.getPlanId());
        }
    }

    private LmsPlanScheduleDO buildSchedule(LmsPlanScheduleSaveReqVO reqVO) {
        LmsPlanScheduleDO schedule = BeanUtils.toBean(reqVO, LmsPlanScheduleDO.class)
                .setCourseId(ObjUtil.defaultIfNull(reqVO.getCourseId(), 0L))
                .setLecturerId(ObjUtil.defaultIfNull(reqVO.getLecturerId(), 0L))
                .setLivePlatform(StrUtil.nullToEmpty(reqVO.getLivePlatform()))
                .setLocation(StrUtil.nullToEmpty(reqVO.getLocation())).setJoinUrl(StrUtil.nullToEmpty(reqVO.getJoinUrl()))
                .setLateMinutes(ObjUtil.defaultIfNull(reqVO.getLateMinutes(), 0));
        // 冗余讲师姓名
        if (schedule.getLecturerId() == 0) {
            return schedule.setLecturerName("");
        }
        lecturerService.validateLecturerList(Collections.singleton(schedule.getLecturerId()));
        return schedule.setLecturerName(lecturerService.getLecturer(schedule.getLecturerId()).getName());
    }

    @VisibleForTesting
    void validateScheduleForSave(LmsPlanScheduleDO schedule) {
        // 1. 校验时间
        if (!schedule.getEndTime().isAfter(schedule.getStartTime())) {
            throw exception(SCHEDULE_TIME_INVALID);
        }
        if (!getSignInEndTime(schedule).isAfter(getSignInStartTime(schedule))) {
            throw exception(SCHEDULE_SIGN_TIME_INVALID);
        }
        // 2. 校验参会链接
        if (StrUtil.isNotEmpty(schedule.getJoinUrl())
                && !StrUtil.startWithAnyIgnoreCase(schedule.getJoinUrl(), "http://", "https://")) {
            throw exception(LESSON_LINK_INVALID);
        }
        // 3. 校验课程在计划内
        if (schedule.getCourseId() > 0) {
            List<LmsPlanCourseDO> planCourses = planService.getPlanCourseList(Collections.singleton(schedule.getPlanId()));
            if (!anyMatch(planCourses, planCourse -> planCourse.getCourseId().equals(schedule.getCourseId()))) {
                throw exception(SCHEDULE_COURSE_NOT_IN_PLAN);
            }
        }
    }

    /**
     * 获得签到开放时间，默认为开始前 30 分钟
     *
     * @param schedule 排课
     * @return 签到开放时间
     */
    static LocalDateTime getSignInStartTime(LmsPlanScheduleDO schedule) {
        return ObjUtil.defaultIfNull(schedule.getSignInStartTime(), schedule.getStartTime().minusMinutes(30));
    }

    /**
     * 获得签到关闭时间，默认为结束时间
     *
     * @param schedule 排课
     * @return 签到关闭时间
     */
    static LocalDateTime getSignInEndTime(LmsPlanScheduleDO schedule) {
        return ObjUtil.defaultIfNull(schedule.getSignInEndTime(), schedule.getEndTime());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤重算
    public void cancelSchedule(Long id) {
        // 1. 校验排课未取消，计划可编辑
        LmsPlanScheduleDO schedule = validateScheduleNormal(id);
        validatePlanEditable(schedule.getPlanId());

        // 2. 取消排课
        if (scheduleMapper.updateByIdAndStatus(id, LmsPlanScheduleStatusEnum.NORMAL.getStatus(),
                new LmsPlanScheduleDO().setStatus(LmsPlanScheduleStatusEnum.CANCELLED.getStatus())) == 0) {
            throw exception(SCHEDULE_CANCELLED);
        }

        // 3. 重算结业，并在提交后使签到令牌失效
        planUserService.recalculatePlan(schedule.getPlanId());
        JdbcUtils.executeAfterCommit(() -> signTokenRedisDAO.delete(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤重算
    public void deleteSchedule(Long id) {
        // 1.1 校验排课存在，计划可编辑
        LmsPlanScheduleDO schedule = validateScheduleExists(id);
        validatePlanEditable(schedule.getPlanId());
        // 1.2 校验没有签到记录
        if (attendanceService.getAttendanceCountByScheduleId(id) > 0) {
            throw exception(SCHEDULE_HAS_ATTENDANCE);
        }

        // 2. 删除排课
        scheduleMapper.deleteById(id);

        // 3. 重算结业，并在提交后使签到令牌失效
        planUserService.recalculatePlan(schedule.getPlanId());
        JdbcUtils.executeAfterCommit(() -> signTokenRedisDAO.delete(id));
    }

    @Override
    public void deleteScheduleByPlanId(Long planId) {
        scheduleMapper.deleteByPlanId(planId);
    }

    @Override
    public void updateScheduleReplayUrl(Long id, String replayUrl) {
        scheduleMapper.updateById(new LmsPlanScheduleDO().setId(id).setReplayUrl(replayUrl));
    }

    @Override
    public LmsPlanScheduleDO validateScheduleExists(Long id) {
        LmsPlanScheduleDO schedule = id == null ? null : scheduleMapper.selectById(id);
        if (schedule == null) {
            throw exception(SCHEDULE_NOT_EXISTS);
        }
        return schedule;
    }

    @VisibleForTesting
    LmsPlanScheduleDO validateScheduleNormal(Long id) {
        LmsPlanScheduleDO schedule = validateScheduleExists(id);
        if (LmsPlanScheduleStatusEnum.CANCELLED.getStatus().equals(schedule.getStatus())) {
            throw exception(SCHEDULE_CANCELLED);
        }
        return schedule;
    }

    @VisibleForTesting
    void validatePlanEditable(Long planId) {
        LmsPlanDO plan = planService.validatePlanExists(planId);
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus())
                && ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_UPDATE);
        }
    }

    @Override
    public List<LmsPlanScheduleDO> getScheduleList(Collection<Long> planIds) {
        return CollUtil.isEmpty(planIds) ? Collections.emptyList() : scheduleMapper.selectListByPlanIds(planIds);
    }

    @Override
    public PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(LmsTeachingSchedulePageReqVO pageReqVO, Collection<Long> lecturerIds) {
        if (lecturerIds != null && lecturerIds.isEmpty()) {
            return PageResult.empty();
        }
        return scheduleMapper.selectPage(pageReqVO, lecturerIds);
    }

    @Override
    public Long getScheduleCountByLecturerId(Long lecturerId) {
        return scheduleMapper.selectCountByLecturerId(lecturerId);
    }

    @Override
    public Long getScheduleCountByCourseId(Long courseId) {
        return scheduleMapper.selectCountByCourseId(courseId);
    }

}
