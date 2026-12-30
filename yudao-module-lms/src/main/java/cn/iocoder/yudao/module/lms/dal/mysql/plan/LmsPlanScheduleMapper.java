package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule.LmsTeachingSchedulePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 培训计划排课 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanScheduleMapper extends BaseMapperX<LmsPlanScheduleDO> {

    /**
     * 查询授课安排分页；讲师编号与计划编号均为空时不限制，否则匹配任一条件
     *
     * @param reqVO       分页查询
     * @param lecturerIds 讲师编号，允许为空
     * @param planIds     协作者/助教的计划编号，允许为空
     * @return 排课分页
     */
    default PageResult<LmsPlanScheduleDO> selectTeachingPage(LmsTeachingSchedulePageReqVO reqVO, Collection<Long> lecturerIds,
                                                             Collection<Long> planIds) {
        LambdaQueryWrapperX<LmsPlanScheduleDO> query = new LambdaQueryWrapperX<LmsPlanScheduleDO>()
                .likeIfPresent(LmsPlanScheduleDO::getTitle, reqVO.getTitle())
                .eqIfPresent(LmsPlanScheduleDO::getType, reqVO.getType())
                .eqIfPresent(LmsPlanScheduleDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(LmsPlanScheduleDO::getStartTime, reqVO.getStartTime());
        boolean lecturerPresent = CollUtil.isNotEmpty(lecturerIds);
        boolean planPresent = CollUtil.isNotEmpty(planIds);
        if (lecturerPresent && planPresent) {
            query.and(wrapper -> wrapper.in(LmsPlanScheduleDO::getLecturerId, lecturerIds)
                    .or().in(LmsPlanScheduleDO::getPlanId, planIds));
        } else if (lecturerPresent) {
            query.in(LmsPlanScheduleDO::getLecturerId, lecturerIds);
        } else if (planPresent) {
            query.in(LmsPlanScheduleDO::getPlanId, planIds);
        }
        query.orderByDesc(LmsPlanScheduleDO::getStartTime).orderByDesc(LmsPlanScheduleDO::getId);
        return selectPage(reqVO, query);
    }

    default List<LmsPlanScheduleDO> selectListByPlanIds(Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsPlanScheduleDO>()
                .in(LmsPlanScheduleDO::getPlanId, planIds)
                .orderByAsc(LmsPlanScheduleDO::getStartTime)
                .orderByAsc(LmsPlanScheduleDO::getId));
    }

    default Long selectCountByLecturerId(Long lecturerId) {
        return selectCount(LmsPlanScheduleDO::getLecturerId, lecturerId);
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsPlanScheduleDO::getCourseId, courseId);
    }

    default int updateForSave(LmsPlanScheduleDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<LmsPlanScheduleDO>()
                .setNullIfAbsent(updateObj, LmsPlanScheduleDO::getSignInStartTime, LmsPlanScheduleDO::getSignInEndTime)
                .eq(LmsPlanScheduleDO::getId, updateObj.getId())
                .eq(LmsPlanScheduleDO::getStatus, LmsPlanScheduleStatusEnum.NORMAL.getStatus()));
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsPlanScheduleDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanScheduleDO>()
                .eq(LmsPlanScheduleDO::getId, id).eq(LmsPlanScheduleDO::getStatus, status));
    }

    default int deleteListByPlanId(Long planId) {
        return delete(LmsPlanScheduleDO::getPlanId, planId);
    }

}
