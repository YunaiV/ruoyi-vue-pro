package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * LMS 培训计划排课 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanScheduleMapper extends BaseMapperX<LmsPlanScheduleDO> {

    default PageResult<LmsPlanScheduleDO> selectPage(LmsTeachingSchedulePageReqVO reqVO, Collection<Long> lecturerIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanScheduleDO>()
                .likeIfPresent(LmsPlanScheduleDO::getTitle, reqVO.getTitle())
                .eqIfPresent(LmsPlanScheduleDO::getType, reqVO.getType())
                .eqIfPresent(LmsPlanScheduleDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(LmsPlanScheduleDO::getStartTime, reqVO.getStartTime())
                .inIfPresent(LmsPlanScheduleDO::getLecturerId, lecturerIds)
                .orderByDesc(LmsPlanScheduleDO::getStartTime)
                .orderByDesc(LmsPlanScheduleDO::getId));
    }

    default List<LmsPlanScheduleDO> selectListByPlanId(Long planId) {
        return selectListByPlanIds(Collections.singleton(planId));
    }

    default List<LmsPlanScheduleDO> selectListByPlanIds(Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanScheduleDO>()
                .in(LmsPlanScheduleDO::getPlanId, planIds)
                .orderByAsc(LmsPlanScheduleDO::getStartTime)
                .orderByAsc(LmsPlanScheduleDO::getId));
    }

    /**
     * 查询讲师在时间段内有冲突的未取消排课
     *
     * @param lecturerId 讲师编号
     * @param startTime  开始时间
     * @param endTime    结束时间
     * @return 排课列表
     */
    default List<LmsPlanScheduleDO> selectListByLecturerIdAndTimeOverlap(Long lecturerId, LocalDateTime startTime,
                                                                       LocalDateTime endTime) {
        return selectList(new LambdaQueryWrapperX<LmsPlanScheduleDO>()
                .eq(LmsPlanScheduleDO::getLecturerId, lecturerId)
                .eq(LmsPlanScheduleDO::getStatus, LmsPlanScheduleStatusEnum.NORMAL.getStatus())
                .lt(LmsPlanScheduleDO::getStartTime, endTime)
                .gt(LmsPlanScheduleDO::getEndTime, startTime));
    }

    default Long selectCountByLecturerId(Long lecturerId) {
        return selectCount(LmsPlanScheduleDO::getLecturerId, lecturerId);
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsPlanScheduleDO::getCourseId, courseId);
    }

    /**
     * 更新排课；签到时间单独设置，支持置空
     *
     * @param updateObj       更新对象
     * @param signInStartTime 签到开放时间，允许为空
     * @param signInEndTime   签到关闭时间，允许为空
     * @return 更新的行数
     */
    default int updateByIdAndSignInTime(LmsPlanScheduleDO updateObj, LocalDateTime signInStartTime, LocalDateTime signInEndTime) {
        return update(updateObj.setSignInStartTime(null).setSignInEndTime(null), new LambdaUpdateWrapper<LmsPlanScheduleDO>()
                .eq(LmsPlanScheduleDO::getId, updateObj.getId())
                .eq(LmsPlanScheduleDO::getStatus, LmsPlanScheduleStatusEnum.NORMAL.getStatus())
                .set(LmsPlanScheduleDO::getSignInStartTime, signInStartTime)
                .set(LmsPlanScheduleDO::getSignInEndTime, signInEndTime));
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsPlanScheduleDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanScheduleDO>()
                .eq(LmsPlanScheduleDO::getId, id).eq(LmsPlanScheduleDO::getStatus, status));
    }

    default int deleteByPlanId(Long planId) {
        return delete(LmsPlanScheduleDO::getPlanId, planId);
    }

}
