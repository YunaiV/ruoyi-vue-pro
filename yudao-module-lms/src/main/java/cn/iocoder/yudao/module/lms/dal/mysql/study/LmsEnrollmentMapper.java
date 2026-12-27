package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 选课记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsEnrollmentMapper extends BaseMapperX<LmsEnrollmentDO> {

    default PageResult<LmsEnrollmentDO> selectPage(LmsEnrollmentPageReqVO reqVO, Collection<Long> userIds, Collection<Long> deptIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .inIfPresent(LmsEnrollmentDO::getUserId, userIds)
                .inIfPresent(LmsEnrollmentDO::getDeptId, deptIds)
                .eqIfPresent(LmsEnrollmentDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsEnrollmentDO::getPlanId, reqVO.getPlanId())
                .eqIfPresent(LmsEnrollmentDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(LmsEnrollmentDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(LmsEnrollmentDO::getId));
    }

    default PageResult<LmsEnrollmentDO> selectPortalPage(LmsPortalMyCoursePageReqVO reqVO, Long userId, Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .inIfPresent(LmsEnrollmentDO::getCourseId, courseIds)
                .eqIfPresent(LmsEnrollmentDO::getStatus, reqVO.getStatus())
                .ne(reqVO.getStatus() == null, LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .orderByDesc(LmsEnrollmentDO::getLastStudyTime)
                .orderByDesc(LmsEnrollmentDO::getId));
    }

    default LmsEnrollmentDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsEnrollmentDO::getId, id);
    }

    default LmsEnrollmentDO selectByUserIdAndCourseIdAndPlanId(Long userId, Long courseId, Long planId) {
        return selectOne(LmsEnrollmentDO::getUserId, userId, LmsEnrollmentDO::getCourseId, courseId,
                LmsEnrollmentDO::getPlanId, planId);
    }

    default List<LmsEnrollmentDO> selectListByUserIdAndPlanId(Long userId, Long planId) {
        return selectList(LmsEnrollmentDO::getUserId, userId, LmsEnrollmentDO::getPlanId, planId);
    }

    default List<LmsEnrollmentDO> selectListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .in(LmsEnrollmentDO::getPlanId, planIds));
    }

    default List<LmsEnrollmentDO> selectListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getPlanId, planId)
                .in(LmsEnrollmentDO::getUserId, userIds));
    }

    default List<LmsEnrollmentDO> selectListByUserIdAndCourseIds(Long userId, Collection<Long> courseIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .in(LmsEnrollmentDO::getCourseId, courseIds));
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsEnrollmentDO::getCourseId, courseId);
    }

    /**
     * 退课；只有未完成的选课允许退课
     *
     * @param id           选课编号
     * @param withdrawTime 退课时间
     * @return 更新的行数
     */
    default int updateWithdrawById(Long id, LocalDateTime withdrawTime) {
        return update(new LmsEnrollmentDO().setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()).setWithdrawTime(withdrawTime),
                new LambdaUpdateWrapper<LmsEnrollmentDO>()
                        .eq(LmsEnrollmentDO::getId, id)
                        // TODO @AI：“LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), LmsEnrollmentStatusEnum.LEARNING.getStatus())” 枚举下？这样更舒服点？
                        .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(), LmsEnrollmentStatusEnum.LEARNING.getStatus()));
    }

    /**
     * 退课的选课原行复活
     *
     * @param id       选课编号
     * @param status   恢复后的状态
     * @param deptId   部门编号
     * @param deadline 截止时间，允许为空
     * @return 更新的行数
     */
    default int updateRejoinById(Long id, Integer status, Long deptId, LocalDateTime deadline) {
        return update(new LmsEnrollmentDO().setStatus(status).setDeptId(deptId), new LambdaUpdateWrapper<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getId, id)
                .eq(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .set(LmsEnrollmentDO::getWithdrawTime, null)
                .set(LmsEnrollmentDO::getDeadline, deadline));
    }

    /**
     * 更新计划课程的选课截止时间
     *
     * @param planId   计划编号
     * @param courseId 课程编号
     * @param deadline 截止时间
     */
    default void updateDeadlineByPlanIdAndCourseId(Long planId, Long courseId, LocalDateTime deadline) {
        update(new LmsEnrollmentDO().setDeadline(deadline), new LambdaUpdateWrapper<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getPlanId, planId)
                .eq(LmsEnrollmentDO::getCourseId, courseId)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.NOT_STARTED.getStatus(),
                        LmsEnrollmentStatusEnum.LEARNING.getStatus()));
    }

    default List<Map<String, Object>> selectFinishCountGroupByDate(LocalDateTime beginTime) {
        return selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select("DATE(finish_time) AS stat_date", "COUNT(*) AS total")
                .eq("status", LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .ge("finish_time", beginTime)
                .groupBy("DATE(finish_time)"));
    }

    default List<Map<String, Object>> selectCreateCountGroupByDate(LocalDateTime beginTime) {
        return selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select("DATE(create_time) AS stat_date", "COUNT(*) AS total")
                .ge("create_time", beginTime)
                .groupBy("DATE(create_time)"));
    }

    /**
     * 按指定列统计选课人次与完课人次，不含退课
     *
     * @param column 分组列
     * @return 统计结果
     */
    private List<Map<String, Object>> selectCountGroupBy(String column) {
        return selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select(column + " AS group_id", "COUNT(*) AS total",
                        "SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.FINISHED.getStatus() + " THEN 1 ELSE 0 END) AS finish_total")
                .ne("status", LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .groupBy(column));
    }

    default List<Map<String, Object>> selectCountGroupByDeptId() {
        return selectCountGroupBy("dept_id");
    }

    default List<Map<String, Object>> selectCountGroupByCourseId() {
        return selectCountGroupBy("course_id");
    }

}
