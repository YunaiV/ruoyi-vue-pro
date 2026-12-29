package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * LMS 培训计划课程 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanCourseMapper extends BaseMapperX<LmsPlanCourseDO> {

    default List<LmsPlanCourseDO> selectListByPlanId(Long planId) {
        return selectListByPlanIds(Collections.singleton(planId));
    }

    default List<LmsPlanCourseDO> selectListByPlanIds(Collection<Long> planIds) {
        // TODO DONE @AI：agents md 加下噢；空集合判断已移出 Mapper，由 Service 保证入参非空
        return selectList(new LambdaQueryWrapperX<LmsPlanCourseDO>()
                .in(LmsPlanCourseDO::getPlanId, planIds)
                .orderByAsc(LmsPlanCourseDO::getSort)
                .orderByAsc(LmsPlanCourseDO::getId));
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsPlanCourseDO::getCourseId, courseId);
    }

    /**
     * 更新计划课程，支持清空截止时间
     *
     * @param updateObj 更新对象
     */
    default void updateForSave(LmsPlanCourseDO updateObj) {
        update(updateObj, new LambdaUpdateWrapperX<LmsPlanCourseDO>()
                .setNullIfAbsent(updateObj, LmsPlanCourseDO::getDeadlineTime)
                .eq(LmsPlanCourseDO::getId, updateObj.getId()));
    }

    default int deleteListByPlanId(Long planId) {
        return delete(LmsPlanCourseDO::getPlanId, planId);
    }

}
