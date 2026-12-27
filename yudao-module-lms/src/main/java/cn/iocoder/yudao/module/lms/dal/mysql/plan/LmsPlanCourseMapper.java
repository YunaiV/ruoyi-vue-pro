package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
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
        return selectList(new LambdaQueryWrapperX<LmsPlanCourseDO>()
                .in(LmsPlanCourseDO::getPlanId, planIds)
                .orderByAsc(LmsPlanCourseDO::getSort)
                .orderByAsc(LmsPlanCourseDO::getId));
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsPlanCourseDO::getCourseId, courseId);
    }

    /**
     * 更新计划课程；截止时间单独设置，支持置空
     *
     * @param updateObj    更新对象
     * @param deadlineTime 截止时间，允许为空
     */
    default void updateByIdAndDeadlineTime(LmsPlanCourseDO updateObj, LocalDateTime deadlineTime) {
        update(updateObj.setDeadlineTime(null), new LambdaUpdateWrapper<LmsPlanCourseDO>()
                .eq(LmsPlanCourseDO::getId, updateObj.getId())
                .set(LmsPlanCourseDO::getDeadlineTime, deadlineTime));
    }

    /**
     * 物理删除计划课程，避免逻辑删除的行占用唯一键
     *
     * @param id 编号
     * @return 删除的行数
     */
    // TODO @AI：不要唯一索引；通过代码确认；然后不用物理删除；这个加到 agents md 里；其它类似的也处理掉；
    @Delete("DELETE FROM lms_plan_course WHERE id = #{id}")
    int deletePhysicallyById(@Param("id") Long id);

    /**
     * 物理删除计划的全部课程
     *
     * @param planId 计划编号
     * @return 删除的行数
     */
    @Delete("DELETE FROM lms_plan_course WHERE plan_id = #{planId}")
    // TODO @AI：不要唯一索引；通过代码确认；然后不用物理删除；这个加到 agents md 里；其它类似的也处理掉；
    int deletePhysicallyByPlanId(@Param("planId") Long planId);

}
