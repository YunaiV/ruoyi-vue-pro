package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.SqlDialectUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRiskPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentRiskTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserRankRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 选课记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsEnrollmentMapper extends BaseMapperX<LmsEnrollmentDO> {

    default PageResult<LmsEnrollmentDO> selectPage(LmsEnrollmentPageReqVO reqVO, Collection<Long> userIds, Collection<Long> deptIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eqIfPresent(LmsEnrollmentDO::getUserId, reqVO.getUserId())
                .inIfPresent(LmsEnrollmentDO::getUserId, userIds)
                .inIfPresent(LmsEnrollmentDO::getDeptId, deptIds)
                .eqIfPresent(LmsEnrollmentDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsEnrollmentDO::getPlanId, reqVO.getPlanId())
                .eqIfPresent(LmsEnrollmentDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(LmsEnrollmentDO::getCreateTime, reqVO.getCreateTime())
                .betweenIfPresent(LmsEnrollmentDO::getFinishTime, reqVO.getFinishTime())
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .orderByDesc(LmsEnrollmentDO::getId));
    }

    default PageResult<LmsEnrollmentDO> selectPageByUserIdAndCourseIds(LmsPortalMyCoursePageReqVO reqVO, Long userId,
                                                                       Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .inIfPresent(LmsEnrollmentDO::getCourseId, courseIds)
                .eqIfPresent(LmsEnrollmentDO::getStatus, reqVO.getStatus())
                .in(reqVO.getStatus() == null, LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .orderByDesc(LmsEnrollmentDO::getLastStudyTime)
                .orderByDesc(LmsEnrollmentDO::getId));
    }

    /**
     * 按编号升序，分批查询课程下指定状态的选课
     *
     * @param courseId 课程编号
     * @param status   状态
     * @param minId    上一批的最大编号，只查询大于它的选课
     * @param limit    每批数量
     * @return 选课列表
     */
    default List<LmsEnrollmentDO> selectListByCourseIdAndStatusAndIdGt(Long courseId, Integer status, Long minId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getCourseId, courseId)
                .eq(LmsEnrollmentDO::getStatus, status)
                .gt(LmsEnrollmentDO::getId, minId)
                .orderByAsc(LmsEnrollmentDO::getId), limit);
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

    default List<LmsEnrollmentDO> selectListByCourseIdAndPlanIdAndUserIds(Long courseId, Long planId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getCourseId, courseId)
                .eq(LmsEnrollmentDO::getPlanId, planId)
                .in(LmsEnrollmentDO::getUserId, userIds));
    }

    /**
     * 查询多名学员在多门课程中的有效选课，不含退课与试学
     *
     * @param userIds   学员用户编号列表
     * @param courseIds 课程编号列表
     * @return 选课列表
     */
    default List<LmsEnrollmentDO> selectListByUserIdsAndCourseIds(Collection<Long> userIds, Collection<Long> courseIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .in(LmsEnrollmentDO::getUserId, userIds)
                .in(LmsEnrollmentDO::getCourseId, courseIds)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    default List<LmsEnrollmentDO> selectListByUserIdAndCourseIds(Long userId, Collection<Long> courseIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .in(LmsEnrollmentDO::getCourseId, courseIds)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    /**
     * 查询学员的有效选课，不含退课与试学
     *
     * @param userId 学员用户编号
     * @return 选课列表
     */
    default List<LmsEnrollmentDO> selectActiveListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getCourseId, courseId)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    default int updateWithdrawByIdAndUnfinished(Long id, LocalDateTime withdrawTime) {
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setStatus(LmsEnrollmentStatusEnum.WITHDRAWN.getStatus())
                .setWithdrawTime(withdrawTime);
        return update(updateObj, new LambdaUpdateWrapper<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getId, id)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.UNFINISHED_STATUSES));
    }

    /**
     * 重置选课：状态、进度与学习时间恢复为未学习，同时清空合规承诺与讲师签字核验
     *
     * @param id     选课编号
     * @param planId 计划编号
     * @return 更新条数
     */
    default int updateResetByIdAndPlanId(Long id, Long planId) {
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setStatus(LmsEnrollmentStatusEnum.NOT_STARTED.getStatus())
                .setProgress(BigDecimal.ZERO).setFinishedLessonCount(0).setEffectiveDuration(0);
        return update(updateObj, new LambdaUpdateWrapperX<LmsEnrollmentDO>()
                .setNullIfAbsent(updateObj, LmsEnrollmentDO::getLastLessonId, LmsEnrollmentDO::getStartTime,
                        LmsEnrollmentDO::getLastStudyTime, LmsEnrollmentDO::getFinishTime,
                        LmsEnrollmentDO::getAcknowledgeTime, LmsEnrollmentDO::getSignOffUserId, LmsEnrollmentDO::getSignOffTime)
                .eq(LmsEnrollmentDO::getId, id)
                .eq(LmsEnrollmentDO::getPlanId, planId));
    }

    /**
     * 重置部分学习记录后，更新选课的状态、进度与完成时间；完成时间单独设置，支持置空
     *
     * @param updateObj 更新对象，必须设置编号
     * @return 更新条数
     */
    default int updateAfterResetById(LmsEnrollmentDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<LmsEnrollmentDO>()
                .setNullIfAbsent(updateObj, LmsEnrollmentDO::getFinishTime)
                .eq(LmsEnrollmentDO::getId, updateObj.getId()));
    }

    /**
     * 更新未完成选课的截止时间；单独设置，支持置空；不包含学员视角试学
     *
     * @param id       选课编号
     * @param deadline 截止时间，允许为空
     * @return 更新条数
     */
    default int updateDeadlineByIdAndUnfinished(Long id, LocalDateTime deadline) {
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setDeadline(deadline);
        return update(updateObj, new LambdaUpdateWrapperX<LmsEnrollmentDO>()
                .setNullIfAbsent(updateObj, LmsEnrollmentDO::getDeadline)
                .eq(LmsEnrollmentDO::getId, id)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.UNFINISHED_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    default int updateRejoinByIdAndWithdrawn(Long id, Integer status, Long deptId, LocalDateTime deadline) {
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setStatus(status).setDeptId(deptId).setDeadline(deadline);
        return update(updateObj, new LambdaUpdateWrapperX<LmsEnrollmentDO>()
                .setNullIfAbsent(updateObj, LmsEnrollmentDO::getWithdrawTime, LmsEnrollmentDO::getDeadline)
                .eq(LmsEnrollmentDO::getId, id)
                .eq(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.WITHDRAWN.getStatus()));
    }

    /**
     * 更新计划课程的未完成选课的截止时间；单独设置，支持置空
     *
     * @param planId   计划编号
     * @param courseId 课程编号
     * @param deadline 截止时间，允许为空
     */
    default void updateListDeadlineByPlanIdAndCourseIdAndUnfinished(Long planId, Long courseId, LocalDateTime deadline) {
        LmsEnrollmentDO updateObj = new LmsEnrollmentDO().setDeadline(deadline);
        update(updateObj, new LambdaUpdateWrapperX<LmsEnrollmentDO>()
                .setNullIfAbsent(updateObj, LmsEnrollmentDO::getDeadline)
                .eq(LmsEnrollmentDO::getPlanId, planId)
                .eq(LmsEnrollmentDO::getCourseId, courseId)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.UNFINISHED_STATUSES));
    }

    default Map<LocalDate, Long> selectFinishCountMapGroupByDate(LocalDateTime beginTime) {
        String dateColumn = SqlDialectUtils.date("finish_time");
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select(dateColumn + " AS statDate", "COUNT(*) AS total")
                .eq("status", LmsEnrollmentStatusEnum.FINISHED.getStatus())
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .ge("finish_time", beginTime)
                .groupBy(dateColumn));
        // 不同数据库返回日期或文本，统一取前 10 位（yyyy-MM-dd）解析
        return convertMap(rows, row -> LocalDate.parse(StrUtil.subPre(MapUtil.getStr(row, "statDate"), 10)),
                row -> MapUtil.getLong(row, "total"));
    }

    default Map<LocalDate, Long> selectCreateCountMapGroupByDate(LocalDateTime beginTime) {
        String dateColumn = SqlDialectUtils.date("create_time");
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select(dateColumn + " AS statDate", "COUNT(*) AS total")
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .ge("create_time", beginTime)
                .groupBy(dateColumn));
        // 不同数据库返回日期或文本，统一取前 10 位（yyyy-MM-dd）解析
        return convertMap(rows, row -> LocalDate.parse(StrUtil.subPre(MapUtil.getStr(row, "statDate"), 10)),
                row -> MapUtil.getLong(row, "total"));
    }

    /**
     * 按部门统计选课人次与完课人次，不含退课
     *
     * @return 统计结果
     */
    default List<LmsEnrollmentGroupStatRespBO> selectCountGroupByDeptId() {
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select("dept_id AS groupId", "COUNT(*) AS total",
                        "SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.FINISHED.getStatus() + " THEN 1 ELSE 0 END) AS finishTotal")
                .in("status", LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .groupBy("dept_id"));
        return BeanUtils.toBean(rows, LmsEnrollmentGroupStatRespBO.class);
    }

    /**
     * 统计学员的学习总览，不含退课与试学
     *
     * @param userId 学员用户编号
     * @return 学习总览；没有选课时各项为 0
     */
    default LmsEnrollmentUserSummaryRespBO selectUserSummaryByUserId(Long userId) {
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<LmsEnrollmentDO>()
                .select("COUNT(*) AS totalCourseCount",
                        "COALESCE(SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.FINISHED.getStatus() + " THEN 1 ELSE 0 END), 0) AS finishedCourseCount",
                        "COALESCE(SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.LEARNING.getStatus() + " THEN 1 ELSE 0 END), 0) AS learningCourseCount",
                        "COALESCE(SUM(effective_duration), 0) AS totalEffectiveDuration")
                .eq("user_id", userId)
                .in("status", LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE));
        // 不同数据库的聚合结果类型不同（Long、BigDecimal 等），统一按数字转换
        Map<String, Object> row = CollUtil.getFirst(rows);
        return new LmsEnrollmentUserSummaryRespBO()
                .setTotalCourseCount(MapUtil.getInt(row, "totalCourseCount", 0))
                .setFinishedCourseCount(MapUtil.getInt(row, "finishedCourseCount", 0))
                .setLearningCourseCount(MapUtil.getInt(row, "learningCourseCount", 0))
                .setTotalEffectiveDuration(MapUtil.getLong(row, "totalEffectiveDuration", 0L));
    }

    /**
     * 按课程统计选课人次与完课人次，不含退课；只返回选课人次最多的前几门课程
     *
     * @param limit 课程数量
     * @return 统计结果，按选课人次倒序
     */
    default List<LmsEnrollmentGroupStatRespBO> selectTopCountGroupByCourseId(int limit) {
        List<Map<String, Object>> rows = selectMapsPage(new Page<Map<String, Object>>(1, limit, false), new QueryWrapper<LmsEnrollmentDO>()
                .select("course_id AS groupId", "COUNT(*) AS total",
                        "SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.FINISHED.getStatus() + " THEN 1 ELSE 0 END) AS finishTotal")
                .in("status", LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .groupBy("course_id")
                .orderByDesc("total").orderByAsc("course_id")).getRecords();
        return BeanUtils.toBean(rows, LmsEnrollmentGroupStatRespBO.class);
    }

    /**
     * 按学员统计有效学习时长、完成课程数与选课总数，不含退课与试学；只返回学习时长最多的前几名学员
     *
     * @param limit 学员数量
     * @return 统计结果，按学习时长倒序
     */
    default List<LmsEnrollmentUserRankRespBO> selectTopDurationGroupByUserId(int limit) {
        List<Map<String, Object>> rows = selectMapsPage(new Page<Map<String, Object>>(1, limit, false), new QueryWrapper<LmsEnrollmentDO>()
                .select("user_id AS userId", "SUM(effective_duration) AS effectiveDuration",
                        "SUM(CASE WHEN status = " + LmsEnrollmentStatusEnum.FINISHED.getStatus() + " THEN 1 ELSE 0 END) AS finishedCourseCount",
                        "COUNT(*) AS totalCourseCount")
                .in("status", LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .groupBy("user_id")
                .having("SUM(effective_duration) > 0")
                .orderByDesc("effectiveDuration").orderByDesc("finishedCourseCount").orderByAsc("user_id")).getRecords();
        return BeanUtils.toBean(rows, LmsEnrollmentUserRankRespBO.class);
    }

    /**
     * 查询学员未完成的有效选课，不含退课与试学；按最近学习时间倒序
     *
     * @param userId 学员用户编号
     * @param limit  数量
     * @return 选课列表
     */
    default List<LmsEnrollmentDO> selectUnfinishedListByUserId(Long userId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eq(LmsEnrollmentDO::getUserId, userId)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.UNFINISHED_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .orderByDesc(LmsEnrollmentDO::getLastStudyTime)
                .orderByDesc(LmsEnrollmentDO::getId), limit);
    }

    /**
     * 查询有效选课，不含退课与试学
     *
     * @param courseId 课程编号；为空时不过滤
     * @param planId   计划编号；为空时不过滤
     * @param deptIds  部门编号列表；为空时不过滤
     * @return 选课列表
     */
    default List<LmsEnrollmentDO> selectActiveList(Long courseId, Long planId, Collection<Long> deptIds) {
        return selectList(new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eqIfPresent(LmsEnrollmentDO::getCourseId, courseId)
                .eqIfPresent(LmsEnrollmentDO::getPlanId, planId)
                .inIfPresent(LmsEnrollmentDO::getDeptId, deptIds)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.ACTIVE_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    /**
     * 查询静默与风险的未完成选课分页，不含退课与试学；按最近学习时间、选课时间、编号升序，从未学习与静默最久的在前
     *
     * @param reqVO             分页查询
     * @param userIds           学员用户编号列表；为空时不过滤
     * @param deptIds           部门编号列表；为空时不过滤
     * @param silentThreshold   静默时间阈值，最近学习时间（从未学习时为选课时间）不晚于它的为静默未学
     * @param now               当前时间，截止时间早于它的为已逾期
     * @param expiringThreshold 临期时间阈值，截止时间不早于当前时间且不晚于它的为临期预警
     * @return 选课分页
     */
    default PageResult<LmsEnrollmentDO> selectRiskPage(LmsEnrollmentRiskPageReqVO reqVO, Collection<Long> userIds,
                                                       Collection<Long> deptIds, LocalDateTime silentThreshold,
                                                       LocalDateTime now, LocalDateTime expiringThreshold) {
        // 1. 风险条件：静默未学、已逾期、临期预警
        Consumer<LambdaQueryWrapper<LmsEnrollmentDO>> silent = wrapper -> wrapper
                .le(LmsEnrollmentDO::getLastStudyTime, silentThreshold)
                .or(nullWrapper -> nullWrapper.isNull(LmsEnrollmentDO::getLastStudyTime)
                        .le(LmsEnrollmentDO::getCreateTime, silentThreshold));
        Consumer<LambdaQueryWrapper<LmsEnrollmentDO>> overdue = wrapper -> wrapper
                .lt(LmsEnrollmentDO::getDeadline, now);
        Consumer<LambdaQueryWrapper<LmsEnrollmentDO>> expiring = wrapper -> wrapper
                .ge(LmsEnrollmentDO::getDeadline, now)
                .le(LmsEnrollmentDO::getDeadline, expiringThreshold);
        Consumer<LambdaQueryWrapper<LmsEnrollmentDO>> risk;
        if (LmsEnrollmentRiskTypeEnum.SILENT.getType().equals(reqVO.getRiskType())) {
            risk = silent;
        } else if (LmsEnrollmentRiskTypeEnum.OVERDUE.getType().equals(reqVO.getRiskType())) {
            risk = overdue;
        } else if (LmsEnrollmentRiskTypeEnum.EXPIRING.getType().equals(reqVO.getRiskType())) {
            risk = expiring;
        } else {
            risk = wrapper -> wrapper.nested(silent).or(overdue).or(expiring);
        }

        // 2. 查询分页
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsEnrollmentDO>()
                .eqIfPresent(LmsEnrollmentDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsEnrollmentDO::getPlanId, reqVO.getPlanId())
                .inIfPresent(LmsEnrollmentDO::getUserId, userIds)
                .inIfPresent(LmsEnrollmentDO::getDeptId, deptIds)
                .in(LmsEnrollmentDO::getStatus, LmsEnrollmentStatusEnum.UNFINISHED_STATUSES)
                .ge(LmsEnrollmentDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .and(risk)
                .orderByAsc(LmsEnrollmentDO::getLastStudyTime)
                .orderByAsc(LmsEnrollmentDO::getCreateTime)
                .orderByAsc(LmsEnrollmentDO::getId));
    }

}
