package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * LMS 培训计划学员 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanUserMapper extends BaseMapperX<LmsPlanUserDO> {

    default PageResult<LmsPlanUserDO> selectPage(LmsPlanUserPageReqVO reqVO, Collection<Long> userIds, Collection<Long> deptIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getPlanId, reqVO.getPlanId())
                .inIfPresent(LmsPlanUserDO::getUserId, userIds)
                .inIfPresent(LmsPlanUserDO::getDeptId, deptIds)
                .eqIfPresent(LmsPlanUserDO::getStatus, reqVO.getStatus())
                .orderByDesc(LmsPlanUserDO::getId));
    }

    default PageResult<LmsPlanUserDO> selectPageByUserIdAndStatuses(LmsPortalPlanPageReqVO reqVO, Long userId,
                                                                    Collection<Integer> statuses) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getUserId, userId)
                .eqIfPresent(LmsPlanUserDO::getStatus, reqVO.getStatus())
                .in(LmsPlanUserDO::getStatus, statuses)
                .orderByDesc(LmsPlanUserDO::getEnrollTime)
                .orderByDesc(LmsPlanUserDO::getId));
    }

    /**
     * 查询场次的考勤分页，以计划学员为主，包含未签到的学员
     *
     * @param pageParam        分页参数
     * @param planId           计划编号
     * @param scheduleId       排课编号
     * @param attendanceStatus 考勤状态，{@link LmsPlanAttendanceDO#STATUS_NONE} 表示未签到，为空表示全部
     * @param statuses         学员状态
     * @return 计划学员分页
     */
    default PageResult<LmsPlanUserDO> selectPageByPlanIdAndScheduleIdAndStatuses(PageParam pageParam, Long planId, Long scheduleId,
                                                                                 Integer attendanceStatus, Collection<Integer> statuses) {
        boolean notSigned = LmsPlanAttendanceDO.STATUS_NONE.equals(attendanceStatus);
        return selectJoinPage(pageParam, LmsPlanUserDO.class, new MPJLambdaWrapper<LmsPlanUserDO>()
                .selectAll(LmsPlanUserDO.class)
                .leftJoin(LmsPlanAttendanceDO.class, on -> on
                        .eq(LmsPlanAttendanceDO::getUserId, LmsPlanUserDO::getUserId)
                        .eq(LmsPlanAttendanceDO::getScheduleId, scheduleId))
                .eq(LmsPlanUserDO::getPlanId, planId)
                .in(LmsPlanUserDO::getStatus, statuses)
                .isNull(notSigned, LmsPlanAttendanceDO::getId)
                .eq(attendanceStatus != null && !notSigned, LmsPlanAttendanceDO::getStatus, attendanceStatus)
                .orderByAsc(LmsPlanUserDO::getId));
    }

    default LmsPlanUserDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsPlanUserDO::getId, id);
    }

    default LmsPlanUserDO selectByPlanIdAndUserId(Long planId, Long userId) {
        return selectOne(LmsPlanUserDO::getPlanId, planId, LmsPlanUserDO::getUserId, userId);
    }

    default LmsPlanUserDO selectByPlanIdAndUserIdForUpdate(Long planId, Long userId) {
        return selectOneForUpdate(LmsPlanUserDO::getPlanId, planId, LmsPlanUserDO::getUserId, userId);
    }

    default List<LmsPlanUserDO> selectListByPlanIdAndStatus(Long planId, Integer status) {
        return selectList(LmsPlanUserDO::getPlanId, planId, LmsPlanUserDO::getStatus, status);
    }

    default List<LmsPlanUserDO> selectListByPlanIdAndStatusForUpdate(Long planId, Integer status) {
        return selectListForUpdate(new LambdaQueryWrapperX<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getPlanId, planId)
                .eq(LmsPlanUserDO::getStatus, status));
    }

    default List<LmsPlanUserDO> selectListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getPlanId, planId)
                .in(LmsPlanUserDO::getUserId, userIds));
    }

    default List<LmsPlanUserDO> selectListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getUserId, userId)
                .in(LmsPlanUserDO::getPlanId, planIds));
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsPlanUserDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getId, id).eq(LmsPlanUserDO::getStatus, status));
    }

    /**
     * 退班学员原行复活，清空退班信息
     *
     * @param id        编号
     * @param updateObj 更新对象
     * @return 更新的行数
     */
    default int updateRejoinByIdAndQuit(Long id, LmsPlanUserDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getId, id)
                .eq(LmsPlanUserDO::getStatus, LmsPlanUserStatusEnum.QUIT.getStatus())
                .set(LmsPlanUserDO::getQuitTime, null)
                .set(LmsPlanUserDO::getQuitReason, ""));
    }

    /**
     * 记录催学时间；指定时间之后已催学过的不更新
     *
     * @param id             编号
     * @param lastRemindTime 本次催学时间
     * @param beforeTime     上次催学时间需早于该时间
     * @return 更新的行数
     */
    default int updateLastRemindTimeByIdAndLastRemindTimeLe(Long id, LocalDateTime lastRemindTime, LocalDateTime beforeTime) {
        LmsPlanUserDO updateObj = new LmsPlanUserDO().setLastRemindTime(lastRemindTime);
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getId, id)
                .and(wrapper -> wrapper.isNull(LmsPlanUserDO::getLastRemindTime)
                        .or().le(LmsPlanUserDO::getLastRemindTime, beforeTime)));
    }

    /**
     * 恢复催学时间，用于催学失败时不占用间隔
     *
     * @param id             编号
     * @param lastRemindTime 原催学时间，允许为空
     */
    default void updateLastRemindTimeById(Long id, LocalDateTime lastRemindTime) {
        update(null, new LambdaUpdateWrapper<LmsPlanUserDO>()
                .eq(LmsPlanUserDO::getId, id)
                .set(LmsPlanUserDO::getLastRemindTime, lastRemindTime));
    }

    default Long selectCountByPlanIdsAndStatuses(Collection<Long> planIds, Collection<Integer> statuses) {
        return selectCount(new LambdaQueryWrapperX<LmsPlanUserDO>()
                .inIfPresent(LmsPlanUserDO::getPlanId, planIds)
                .in(LmsPlanUserDO::getStatus, statuses));
    }

}
