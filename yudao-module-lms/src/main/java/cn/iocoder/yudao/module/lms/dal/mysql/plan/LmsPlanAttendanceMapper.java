package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 培训计划签到 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanAttendanceMapper extends BaseMapperX<LmsPlanAttendanceDO> {

    default LmsPlanAttendanceDO selectByScheduleIdAndUserId(Long scheduleId, Long userId) {
        return selectOne(LmsPlanAttendanceDO::getScheduleId, scheduleId, LmsPlanAttendanceDO::getUserId, userId);
    }

    default List<LmsPlanAttendanceDO> selectListByScheduleIdAndUserIds(Long scheduleId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanAttendanceDO>()
                .eq(LmsPlanAttendanceDO::getScheduleId, scheduleId)
                .in(LmsPlanAttendanceDO::getUserId, userIds));
    }

    default List<LmsPlanAttendanceDO> selectListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanAttendanceDO>()
                .eq(LmsPlanAttendanceDO::getPlanId, planId)
                .in(LmsPlanAttendanceDO::getUserId, userIds));
    }

    default List<LmsPlanAttendanceDO> selectListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanAttendanceDO>()
                .eq(LmsPlanAttendanceDO::getUserId, userId)
                .in(LmsPlanAttendanceDO::getPlanId, planIds));
    }

    default Long selectCountByScheduleId(Long scheduleId) {
        return selectCount(LmsPlanAttendanceDO::getScheduleId, scheduleId);
    }

}
