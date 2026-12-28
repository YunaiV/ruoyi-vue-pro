package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.CaseInsensitiveResultMap;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorAnswerPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamMarkingStatRespBO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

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
        return selectFirstOne(ExamAnswerDO::getCandidateId, candidateId, ExamAnswerDO::getStatus, status);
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

    default PageResult<ExamAnswerDO> selectPageByMark(ExamMarkPageReqVO reqVO, Collection<Long> examinationIds,
                                                       Long markerUserId) {
        LambdaQueryWrapperX<ExamAnswerDO> query = new LambdaQueryWrapperX<ExamAnswerDO>()
                .inIfPresent(ExamAnswerDO::getExaminationId, examinationIds)
                .eqIfPresent(ExamAnswerDO::getExaminationId, reqVO.getExaminationId())
                .eqIfPresent(ExamAnswerDO::getMarkStatus, reqVO.getMarkStatus())
                .betweenIfPresent(ExamAnswerDO::getSubmitTime, reqVO.getSubmitTime());
        query.in(ExamAnswerDO::getMarkStatus, ExamAnswerMarkStatusEnum.PENDING.getStatus(),
                        ExamAnswerMarkStatusEnum.FINISHED.getStatus())
                .ne(ExamAnswerDO::getStatus, ExamAnswerStatusEnum.INVALID.getStatus());
        // 普通阅卷人仅可查看待阅卷答卷以及自己批阅完成的答卷
        if (markerUserId != null) {
            query.and(sub -> sub.eq(ExamAnswerDO::getMarkStatus, ExamAnswerMarkStatusEnum.PENDING.getStatus())
                    .or().eq(ExamAnswerDO::getMarkerUserId, markerUserId));
        }
        query.orderByAsc(ExamAnswerDO::getMarkStatus)
                .orderByAsc(ExamAnswerDO::getSubmitTime)
                .orderByAsc(ExamAnswerDO::getId);
        return selectPage(reqVO, query);
    }

    default List<Long> selectIdListByStatusAndDeadlineTimeBefore(Integer status, LocalDateTime deadlineTime,
                                                                 int limit) {
        return convertList(selectListLimitN(new LambdaQueryWrapperX<ExamAnswerDO>()
                .select(ExamAnswerDO::getId)
                .eq(ExamAnswerDO::getStatus, status)
                .lt(ExamAnswerDO::getDeadlineTime, deadlineTime)
                .orderByAsc(ExamAnswerDO::getDeadlineTime), limit), ExamAnswerDO::getId);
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

    default List<ExamMarkingStatRespBO> selectMarkingStatListGroupByExaminationId(Integer status) {
        return selectJoinList(ExamMarkingStatRespBO.class, new MPJLambdaWrapper<ExamAnswerDO>()
                .selectAs(ExamAnswerDO::getExaminationId, ExamMarkingStatRespBO::getExaminationId)
                .selectCount(ExamAnswerDO::getId, ExamMarkingStatRespBO::getCount)
                .selectMin(ExamAnswerDO::getSubmitTime, ExamMarkingStatRespBO::getFirstSubmitTime)
                .eq(ExamAnswerDO::getStatus, status)
                .groupBy(ExamAnswerDO::getExaminationId));
    }

    /**
     * 按交卷日期统计；已作废的答卷不参与统计
     *
     * @return 每天一行：stat_date 交卷日期，total_count 交卷数，finished_count 已出分数，passed_count 及格数
     */
    // TODO @AI：可以不写这种复杂 SQL 么？通过编码可以么？
    @Select("SELECT CAST(submit_time AS DATE) AS stat_date, COUNT(*) AS total_count,"
            + " SUM(CASE WHEN status = #{finishedStatus} THEN 1 ELSE 0 END) AS finished_count,"
            + " SUM(CASE WHEN status = #{finishedStatus} AND passed = #{passed} THEN 1 ELSE 0 END) AS passed_count"
            + " FROM exam_answer WHERE submit_time >= #{beginTime} AND submit_time < #{endTime}"
            + " AND status <> #{invalidStatus} AND deleted = #{deleted} GROUP BY CAST(submit_time AS DATE)")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectDailyStatList(@Param("beginTime") LocalDateTime beginTime,
                                                  @Param("endTime") LocalDateTime endTime,
                                                  @Param("finishedStatus") Integer finishedStatus,
                                                  @Param("invalidStatus") Integer invalidStatus,
                                                  @Param("passed") Boolean passed,
                                                  @Param("deleted") Boolean deleted);

    default int updateByIdAndStatus(Long id, Integer status, ExamAnswerDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id).eq(ExamAnswerDO::getStatus, status));
    }

    default int updateSwitchCountIncr(Long id) {
        return update(null, new LambdaUpdateWrapper<ExamAnswerDO>()
                .eq(ExamAnswerDO::getId, id)
                .setIncrBy(ExamAnswerDO::getSwitchCount, 1));
    }

}
