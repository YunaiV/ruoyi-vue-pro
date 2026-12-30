package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule.LmsPlanScheduleSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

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
        // 1. 校验计划、课程与讲师
        validatePlanEditable(createReqVO.getPlanId());
        LmsPlanScheduleDO schedule = buildSchedule(createReqVO);
        validateScheduleCourse(schedule);

        // 2. 插入排课
        schedule.setStatus(LmsPlanScheduleStatusEnum.NORMAL.getStatus());
        scheduleMapper.insert(schedule);
        return schedule.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(LmsPlanScheduleSaveReqVO updateReqVO) {
        // 1.1 校验排课存在且未取消
        LmsPlanScheduleDO old = validateScheduleNormal(updateReqVO.getId());
        if (ObjUtil.notEqual(old.getPlanId(), updateReqVO.getPlanId())) {
            throw exception(SCHEDULE_NOT_EXISTS);
        }
        // 1.2 校验计划、课程与讲师
        validatePlanEditable(old.getPlanId());
        LmsPlanScheduleDO updateObj = buildSchedule(updateReqVO);
        validateScheduleCourse(updateObj);

        // 2. 更新排课
        int updateCount = scheduleMapper.updateForSave(updateObj);
        if (updateCount == 0) {
            throw exception(SCHEDULE_CANCELLED);
        }

        // 3. 必到变化时，重算结业
        if (ObjUtil.notEqual(old.getRequired(), updateReqVO.getRequired())) {
            planUserService.recalculatePlan(old.getPlanId());
        }
    }

    /**
     * 构建排课，未填写的字段使用默认值，并冗余讲师姓名
     *
     * @param reqVO 保存信息
     * @return 排课
     */
    private LmsPlanScheduleDO buildSchedule(LmsPlanScheduleSaveReqVO reqVO) {
        LmsPlanScheduleDO schedule = BeanUtils.toBean(reqVO, LmsPlanScheduleDO.class)
                .setCourseId(ObjUtil.defaultIfNull(reqVO.getCourseId(), 0L))
                .setLecturerId(ObjUtil.defaultIfNull(reqVO.getLecturerId(), 0L))
                .setLivePlatform(StrUtil.nullToEmpty(reqVO.getLivePlatform()))
                .setLocation(StrUtil.nullToEmpty(reqVO.getLocation())).setJoinUrl(StrUtil.nullToEmpty(reqVO.getJoinUrl()))
                .setLateMinutes(ObjUtil.defaultIfNull(reqVO.getLateMinutes(), 0));
        // 冗余讲师姓名
        String lecturerName = "";
        if (schedule.getLecturerId() > 0) {
            lecturerService.validateLecturerList(Collections.singleton(schedule.getLecturerId()));
            LmsLecturerDO lecturer = lecturerService.getLecturer(schedule.getLecturerId());
            lecturerName = lecturer.getName();
        }
        schedule.setLecturerName(lecturerName);
        return schedule;
    }

    @VisibleForTesting
    void validateScheduleCourse(LmsPlanScheduleDO schedule) {
        if (schedule.getCourseId() == 0) {
            return;
        }
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(Collections.singleton(schedule.getPlanId()));
        if (!anyMatch(planCourses, planCourse -> planCourse.getCourseId().equals(schedule.getCourseId()))) {
            throw exception(SCHEDULE_COURSE_NOT_IN_PLAN);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelSchedule(Long id) {
        // 1. 校验排课未取消，计划可编辑
        LmsPlanScheduleDO schedule = validateScheduleNormal(id);
        validatePlanEditable(schedule.getPlanId());

        // 2. 取消排课
        LmsPlanScheduleDO updateObj = new LmsPlanScheduleDO().setStatus(LmsPlanScheduleStatusEnum.CANCELLED.getStatus());
        int updateCount = scheduleMapper.updateByIdAndStatus(id, LmsPlanScheduleStatusEnum.NORMAL.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(SCHEDULE_CANCELLED);
        }

        // 3. 重算结业，并在提交后使签到令牌失效
        planUserService.recalculatePlan(schedule.getPlanId());
        JdbcUtils.executeAfterCommit(() -> signTokenRedisDAO.delete(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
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
    public void deleteScheduleListByPlanId(Long planId) {
        scheduleMapper.deleteListByPlanId(planId);
    }

    @Override
    public void updateScheduleReplayUrl(Long id, String replayUrl) {
        LmsPlanScheduleDO updateObj = new LmsPlanScheduleDO().setId(id).setReplayUrl(replayUrl);
        scheduleMapper.updateById(updateObj);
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
        if (ObjectUtils.notEqualsAny(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus(),
                LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_UPDATE);
        }
    }

    @Override
    public LmsPlanScheduleDO getSchedule(Long id) {
        return scheduleMapper.selectById(id);
    }

    @Override
    public List<LmsPlanScheduleDO> getScheduleListByPlanId(Long planId) {
        planService.validatePlanExists(planId);
        return scheduleMapper.selectListByPlanIds(Collections.singleton(planId));
    }

    @Override
    public List<LmsPlanScheduleDO> getScheduleListByPlanIds(Collection<Long> planIds) {
        return CollUtil.isEmpty(planIds) ? Collections.emptyList() : scheduleMapper.selectListByPlanIds(planIds);
    }

    @Override
    public PageResult<LmsPlanScheduleDO> getTeachingSchedulePage(LmsTeachingSchedulePageReqVO pageReqVO, Collection<Long> lecturerIds,
                                                                 Collection<Long> planIds) {
        boolean unlimited = lecturerIds == null && planIds == null;
        if (!unlimited && CollUtil.isEmpty(lecturerIds) && CollUtil.isEmpty(planIds)) {
            return PageResult.empty();
        }
        return scheduleMapper.selectTeachingPage(pageReqVO, lecturerIds, planIds);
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
