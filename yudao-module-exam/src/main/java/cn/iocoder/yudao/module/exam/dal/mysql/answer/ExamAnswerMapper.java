package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkClaimScopeEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考生答卷 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamAnswerMapper extends BaseMapperX<ExamAnswerDO> {

    default ExamAnswerDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ExamAnswerDO::getId, id);
    }

    default ExamAnswerDO selectByIdAndUserId(Long id, Long userId) {
        return selectOne(ExamAnswerDO::getId, id, ExamAnswerDO::getUserId, userId);
    }

    default ExamAnswerDO selectByCandidateIdAndStatus(Long candidateId, Integer status) {
        return selectOne(ExamAnswerDO::getCandidateId, candidateId, ExamAnswerDO::getStatus, status);
    }

    default ExamAnswerDO selectByCandidateIdAndStatusForUpdate(Long candidateId, Integer status) {
        return selectOneForUpdate(ExamAnswerDO::getCandidateId, candidateId, ExamAnswerDO::getStatus, status);
    }

    default List<ExamAnswerDO> selectListByUserIdAndQuestionIdAndStatus(Long userId, Long questionId, Integer status) {
        return selectJoinList(ExamAnswerDO.class, new MPJLambdaWrapper<ExamAnswerDO>()
                .selectAll(ExamAnswerDO.class)
                .innerJoin(ExamAnswerQuestionDO.class, ExamAnswerQuestionDO::getAnswerId, ExamAnswerDO::getId)
                .eq(ExamAnswerDO::getUserId, userId)
                .eq(ExamAnswerDO::getStatus, status)
                .eq(ExamAnswerQuestionDO::getQuestionId, questionId));
    }

    default List<ExamAnswerDO> selectListByCandidateIds(Collection<Long> candidateIds) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerDO>()
                .in(ExamAnswerDO::getCandidateId, candidateIds)
                .orderByAsc(ExamAnswerDO::getAttemptIndex));
    }

    default List<ExamAnswerDO> selectListByExaminationId(Long examinationId) {
        return selectList(ExamAnswerDO::getExaminationId, examinationId);
    }

    default List<ExamAnswerDO> selectListByExaminationIdAndStatusAndSubmitTime(Long examinationId, Integer status,
                                                                               LocalDateTime[] submitTime) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eqIfPresent(ExamAnswerDO::getExaminationId, examinationId)
                .eq(ExamAnswerDO::getStatus, status)
                .betweenIfPresent(ExamAnswerDO::getSubmitTime, submitTime));
    }

    default List<ExamAnswerDO> selectListByExaminationIdAndStatuses(Long examinationId, Collection<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, examinationId)
                .in(ExamAnswerDO::getStatus, statuses)
                .orderByAsc(ExamAnswerDO::getId));
    }

    default PageResult<ExamAnswerDO> selectPageByUserIdAndNotStatus(PageParam pageParam, Long userId,
                                                                     Integer status) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getUserId, userId)
                .ne(ExamAnswerDO::getStatus, status)
                .orderByDesc(ExamAnswerDO::getId));
    }

    default PageResult<ExamAnswerDO> selectPageByMonitor(ExamMonitorAnswerPageReqVO reqVO,
                                                          Collection<Long> userIds, LocalDateTime onlineTime) {
        LambdaQueryWrapperX<ExamAnswerDO> query = new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, reqVO.getExaminationId())
                .inIfPresent(ExamAnswerDO::getUserId, userIds)
                .eqIfPresent(ExamAnswerDO::getStatus, reqVO.getStatus());
        if (Boolean.TRUE.equals(reqVO.getOnline())) {
            query.eq(ExamAnswerDO::getStatus, ExamAnswerStatusEnum.ANSWERING.getStatus())
                    .ge(ExamAnswerDO::getLastHeartbeatTime, onlineTime);
        } else if (Boolean.FALSE.equals(reqVO.getOnline())) {
            query.eq(ExamAnswerDO::getStatus, ExamAnswerStatusEnum.ANSWERING.getStatus())
                    .and(sub -> sub.lt(ExamAnswerDO::getLastHeartbeatTime, onlineTime)
                            .or().isNull(ExamAnswerDO::getLastHeartbeatTime));
        }
        query.orderByAsc(ExamAnswerDO::getStatus).orderByDesc(ExamAnswerDO::getSwitchCount)
                .orderByAsc(ExamAnswerDO::getId);
        return selectPage(reqVO, query);
    }

    /**
     * 查询阅卷的答卷分页
     *
     * @param reqVO 分页查询
     * @param examinationIds 考试编号集合；为 null 时不过滤
     * @param userId 当前用户编号，用于筛选本人领取、批阅的答卷
     * @param queryAll 是否查看全部；为否时，只包含待阅卷答卷以及本人批阅完成的答卷
     * @return 答卷分页
     */
    default PageResult<ExamAnswerDO> selectPageByMark(ExamMarkPageReqVO reqVO, Collection<Long> examinationIds,
                                                       Long userId, boolean queryAll) {
        LambdaQueryWrapperX<ExamAnswerDO> query = new LambdaQueryWrapperX<ExamAnswerDO>()
                .inIfPresent(ExamAnswerDO::getExaminationId, examinationIds)
                .eqIfPresent(ExamAnswerDO::getExaminationId, reqVO.getExaminationId())
                .eqIfPresent(ExamAnswerDO::getMarkStatus, reqVO.getMarkStatus())
                .betweenIfPresent(ExamAnswerDO::getSubmitTime, reqVO.getSubmitTime());
        query.in(ExamAnswerDO::getMarkStatus, ExamAnswerMarkStatusEnum.PENDING.getStatus(),
                        ExamAnswerMarkStatusEnum.FINISHED.getStatus())
                .ne(ExamAnswerDO::getStatus, ExamAnswerStatusEnum.INVALID.getStatus());
        // 普通阅卷人仅可查看待阅卷答卷以及自己批阅完成的答卷
        if (!queryAll) {
            query.and(sub -> sub.eq(ExamAnswerDO::getMarkStatus, ExamAnswerMarkStatusEnum.PENDING.getStatus())
                    .or().eq(ExamAnswerDO::getMarkerUserId, userId));
        }
        // 领卷范围
        if (ExamMarkClaimScopeEnum.MINE.getScope().equals(reqVO.getClaimScope())) {
            query.eq(ExamAnswerDO::getMarkerUserId, userId);
        } else if (ExamMarkClaimScopeEnum.UNCLAIMED.getScope().equals(reqVO.getClaimScope())) {
            query.eq(ExamAnswerDO::getMarkStatus, ExamAnswerMarkStatusEnum.PENDING.getStatus())
                    .isNull(ExamAnswerDO::getMarkerUserId);
        }
        query.orderByAsc(ExamAnswerDO::getMarkStatus)
                .orderByAsc(ExamAnswerDO::getSubmitTime)
                .orderByAsc(ExamAnswerDO::getId);
        return selectPage(reqVO, query);
    }

    /**
     * 按截止时间升序，查询截止时间早于指定时间的答卷
     *
     * @param status 答卷状态
     * @param deadlineTime 截止时间
     * @param excludeExaminationIds 排除的考试编号集合；为空时不排除
     * @param limit 数量
     * @return 答卷列表
     */
    default List<ExamAnswerDO> selectListByStatusAndDeadlineTimeBefore(Integer status, LocalDateTime deadlineTime,
                                                                       Collection<Long> excludeExaminationIds,
                                                                       int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getStatus, status)
                .lt(ExamAnswerDO::getDeadlineTime, deadlineTime)
                .notIn(CollUtil.isNotEmpty(excludeExaminationIds), ExamAnswerDO::getExaminationId, excludeExaminationIds)
                .orderByAsc(ExamAnswerDO::getDeadlineTime), limit);
    }

    default ExamAnswerDO selectFirstByExaminationIdAndStatusAndMarkStatusAndMarkerUserIdIsNull(
            Long examinationId, Integer status, Integer markStatus) {
        return selectFirstOne(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, examinationId)
                .eq(ExamAnswerDO::getStatus, status)
                .eq(ExamAnswerDO::getMarkStatus, markStatus)
                .isNull(ExamAnswerDO::getMarkerUserId)
                .orderByAsc(ExamAnswerDO::getSubmitTime)
                .orderByAsc(ExamAnswerDO::getId));
    }

    default ExamAnswerDO selectLastByExaminationIdAndStatusOrderByDeadlineTime(Long examinationId, Integer status) {
        return selectFirstOne(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, examinationId)
                .eq(ExamAnswerDO::getStatus, status)
                .orderByDesc(ExamAnswerDO::getDeadlineTime));
    }

    default Long selectCountByExaminationIdAndStatuses(Long examinationId, Collection<Integer> statuses) {
        return selectCount(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, examinationId)
                .in(ExamAnswerDO::getStatus, statuses));
    }

    default Long selectCountByExaminationIdAndStatus(Long examinationId, Integer status,
                                                     LocalDateTime lastHeartbeatTime, Integer switchCount) {
        return selectCount(new LambdaQueryWrapperX<ExamAnswerDO>()
                .eq(ExamAnswerDO::getExaminationId, examinationId)
                .eq(ExamAnswerDO::getStatus, status)
                .gtIfPresent(ExamAnswerDO::getLastHeartbeatTime, lastHeartbeatTime)
                .geIfPresent(ExamAnswerDO::getSwitchCount, switchCount));
    }

    default Map<Long, Map<Integer, Long>> selectCountMapGroupByExaminationIdAndStatus(Collection<Long> examinationIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamAnswerDO>()
                .select("examination_id, status, COUNT(id) AS total_count")
                .in("examination_id", examinationIds)
                .groupBy("examination_id", "status"));
        Map<Long, Map<Integer, Long>> countMap = new HashMap<>();
        for (Map<String, Object> row : result) {
            countMap.computeIfAbsent(MapUtil.getLong(row, "examination_id"), id -> new HashMap<>())
                    .put(MapUtil.getInt(row, "status"), MapUtil.getLong(row, "total_count", 0L));
        }
        return countMap;
    }

    default List<ExamHomeRespVO.MarkingExam> selectMarkingStatListGroupByExaminationId(Integer status) {
        return selectJoinList(ExamHomeRespVO.MarkingExam.class, new MPJLambdaWrapper<ExamAnswerDO>()
                .selectAs(ExamAnswerDO::getExaminationId, ExamHomeRespVO.MarkingExam::getId)
                .selectCount(ExamAnswerDO::getId, ExamHomeRespVO.MarkingExam::getMarkingCount)
                .selectMin(ExamAnswerDO::getSubmitTime, ExamHomeRespVO.MarkingExam::getFirstSubmitTime)
                .eq(ExamAnswerDO::getStatus, status)
                .groupBy(ExamAnswerDO::getExaminationId));
    }

    default List<ExamAnswerDO> selectListBySubmitTimeAndStatusNe(LocalDateTime beginTime, LocalDateTime endTime,
                                                                 Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerDO>()
                .ge(ExamAnswerDO::getSubmitTime, beginTime)
                .lt(ExamAnswerDO::getSubmitTime, endTime)
                .ne(ExamAnswerDO::getStatus, status));
    }

    default int updateByIdAndStatus(Long id, Integer status, ExamAnswerDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id).eq(ExamAnswerDO::getStatus, status));
    }

    default int updateMarkerUserIdByIdAndStatusAndMarkStatusIfNull(Long id, Integer status, Integer markStatus,
                                                                   Long markerUserId) {
        ExamAnswerDO updateObj = new ExamAnswerDO().setMarkerUserId(markerUserId);
        return update(updateObj, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id)
                .eq(ExamAnswerDO::getStatus, status)
                .eq(ExamAnswerDO::getMarkStatus, markStatus)
                .isNull(ExamAnswerDO::getMarkerUserId));
    }

    default int updateMarkerUserIdToNullByIdAndStatusAndMarkStatusAndMarkerUserId(
            Long id, Integer status, Integer markStatus, Long markerUserId) {
        return update(null, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id)
                .eq(ExamAnswerDO::getStatus, status)
                .eq(ExamAnswerDO::getMarkStatus, markStatus)
                .eq(ExamAnswerDO::getMarkerUserId, markerUserId)
                .set(ExamAnswerDO::getMarkerUserId, null));
    }

    /**
     * 将答卷恢复为待阅卷：清空阅卷时间与是否及格，并取消单份公布
     *
     * @param id 编号
     * @param status 当前的答卷状态
     * @param releaseMarker 是否同时清空阅卷人
     * @return 更新的行数
     */
    default int updateMarkStatusToPendingByIdAndStatus(Long id, Integer status, boolean releaseMarker) {
        ExamAnswerDO updateObj = new ExamAnswerDO().setStatus(ExamAnswerStatusEnum.MARKING.getStatus())
                .setMarkStatus(ExamAnswerMarkStatusEnum.PENDING.getStatus()).setScorePublished(false);
        return update(updateObj, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id)
                .eq(ExamAnswerDO::getStatus, status)
                .set(ExamAnswerDO::getMarkTime, null)
                .set(ExamAnswerDO::getPassed, null)
                .set(releaseMarker, ExamAnswerDO::getMarkerUserId, null));
    }

    default int updateSwitchCountIncr(Long id) {
        return update(null, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id)
                .setIncrBy(ExamAnswerDO::getSwitchCount, 1));
    }

    /**
     * 按考试编号，统计参考人数；同一考生多次作答只计 1 人
     *
     * @param examinationIds 考试编号数组；为空时统计全部考试
     * @return 考试编号与参考人数的映射；没有人参考的不返回
     */
    default Map<Long, Long> selectUserCountMapGroupByExaminationId(Collection<Long> examinationIds) {
        QueryWrapperX<ExamAnswerDO> query = new QueryWrapperX<>();
        query.select("examination_id, COUNT(DISTINCT user_id) AS total_count");
        query.inIfPresent("examination_id", examinationIds);
        query.groupBy("examination_id");
        List<Map<String, Object>> result = selectMaps(query);
        return convertMap(result, row -> MapUtil.getLong(row, "examination_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}
