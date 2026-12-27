package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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

    default List<LmsPlanAttendanceDO> selectListByPlanIdAndUserId(Long planId, Long userId) {
        return selectList(LmsPlanAttendanceDO::getPlanId, planId, LmsPlanAttendanceDO::getUserId, userId);
    }

    default List<LmsPlanAttendanceDO> selectListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanAttendanceDO>()
                .eq(LmsPlanAttendanceDO::getUserId, userId)
                .in(LmsPlanAttendanceDO::getPlanId, planIds));
    }

    /**
     * 更新考勤；已是指定签到方式的不更新
     *
     * @param id        编号
     * @param signType  不允许覆盖的签到方式
     * @param updateObj 更新对象
     * @return 更新的行数
     */
    default int updateByIdAndSignTypeNot(Long id, Integer signType, LmsPlanAttendanceDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanAttendanceDO>()
                .eq(LmsPlanAttendanceDO::getId, id).ne(LmsPlanAttendanceDO::getSignType, signType));
    }

    default Long selectCountByScheduleId(Long scheduleId) {
        return selectCount(LmsPlanAttendanceDO::getScheduleId, scheduleId);
    }

}
