package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamQuestionScoreStatRespBO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 答卷试题 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamAnswerQuestionMapper extends BaseMapperX<ExamAnswerQuestionDO> {

    default List<ExamAnswerQuestionDO> selectListByAnswerId(Long answerId) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerQuestionDO>()
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .orderByAsc(ExamAnswerQuestionDO::getSort));
    }

    default List<ExamAnswerQuestionDO> selectListByAnswerIdAndIds(Long answerId, Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerQuestionDO>()
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .in(ExamAnswerQuestionDO::getId, ids));
    }

    default ExamAnswerQuestionDO selectByIdAndAnswerId(Long id, Long answerId) {
        return selectOne(ExamAnswerQuestionDO::getId, id,
                ExamAnswerQuestionDO::getAnswerId, answerId);
    }

    default List<ExamAnswerQuestionDO> selectListByExaminationIdAndQuestionIdAndStatuses(Long examinationId, Long questionId,
                                                                                         Collection<Integer> statuses) {
        return selectJoinList(ExamAnswerQuestionDO.class, new MPJLambdaWrapper<ExamAnswerQuestionDO>()
                .selectAll(ExamAnswerQuestionDO.class)
                .innerJoin(ExamAnswerDO.class, ExamAnswerDO::getId, ExamAnswerQuestionDO::getAnswerId)
                .eq(ExamAnswerQuestionDO::getExaminationId, examinationId)
                .eq(ExamAnswerQuestionDO::getQuestionId, questionId)
                .in(ExamAnswerDO::getStatus, statuses)
                .orderByAsc(ExamAnswerQuestionDO::getId));
    }

    /**
     * 查询考试中已作答的试题；试题快照较大，只返回答卷编号与更新时间
     */
    default List<ExamAnswerQuestionDO> selectAnsweredListByExaminationId(Long examinationId, String emptyAnswer) {
        return selectList(new QueryWrapper<ExamAnswerQuestionDO>()
                .select("answer_id", "update_time")
                .eq("examination_id", examinationId)
                .isNotNull("user_answer")
                .ne("user_answer", emptyAnswer));
    }

    default ExamAnswerQuestionDO selectFirstByExaminationIdAndQuestionId(Long examinationId, Long questionId) {
        return selectFirstOne(ExamAnswerQuestionDO::getExaminationId, examinationId,
                ExamAnswerQuestionDO::getQuestionId, questionId);
    }

    default ExamAnswerQuestionDO selectByAnswerIdAndQuestionId(Long answerId, Long questionId) {
        return selectOne(ExamAnswerQuestionDO::getAnswerId, answerId,
                ExamAnswerQuestionDO::getQuestionId, questionId);
    }

    default Map<Long, Long> selectAnsweredCountMapGroupByAnswerId(Collection<Long> answerIds, String emptyAnswer) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamAnswerQuestionDO>()
                .select("answer_id, COUNT(id) AS total_count")
                .in("answer_id", answerIds)
                .isNotNull("user_answer")
                .ne("user_answer", emptyAnswer)
                .groupBy("answer_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "answer_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Map<Long, Map<Integer, Long>> selectCountMapGroupByAnswerIdAndMarkStatus(Collection<Long> answerIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamAnswerQuestionDO>()
                .select("answer_id, mark_status, COUNT(id) AS total_count")
                .in("answer_id", answerIds)
                .groupBy("answer_id", "mark_status"));
        Map<Long, Map<Integer, Long>> countMap = new HashMap<>();
        for (Map<String, Object> row : result) {
            countMap.computeIfAbsent(MapUtil.getLong(row, "answer_id"), id -> new HashMap<>())
                    .put(MapUtil.getInt(row, "mark_status"), MapUtil.getLong(row, "total_count", 0L));
        }
        return countMap;
    }

    default Map<Integer, Long> selectCountMapGroupByResult(Long questionId, Integer answerStatus) {
        List<Map<String, Object>> result = selectJoinMaps(new MPJLambdaWrapper<ExamAnswerQuestionDO>()
                .selectAs(ExamAnswerQuestionDO::getResult, "result")
                .selectCount(ExamAnswerQuestionDO::getId, "total_count")
                .innerJoin(ExamAnswerDO.class, ExamAnswerDO::getId, ExamAnswerQuestionDO::getAnswerId)
                .eq(ExamAnswerQuestionDO::getQuestionId, questionId)
                .eq(ExamAnswerDO::getStatus, answerStatus)
                .groupBy(ExamAnswerQuestionDO::getResult));
        return convertMap(result, row -> MapUtil.getInt(row, "result"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default List<ExamQuestionScoreStatRespBO> selectScoreStatListByExaminationId(Long examinationId, Integer answerStatus) {
        return selectJoinList(ExamQuestionScoreStatRespBO.class, new MPJLambdaWrapper<ExamAnswerQuestionDO>()
                .selectAs(ExamAnswerQuestionDO::getQuestionId, ExamQuestionScoreStatRespBO::getQuestionId)
                .selectAs(ExamAnswerQuestionDO::getQuestionType, ExamQuestionScoreStatRespBO::getQuestionType)
                .selectAs(ExamAnswerQuestionDO::getResult, ExamQuestionScoreStatRespBO::getResult)
                .selectCount(ExamAnswerQuestionDO::getId, ExamQuestionScoreStatRespBO::getCount)
                .selectSum(ExamAnswerQuestionDO::getFinalScore, ExamQuestionScoreStatRespBO::getFinalScore)
                .selectSum(ExamAnswerQuestionDO::getFullScore, ExamQuestionScoreStatRespBO::getFullScore)
                .innerJoin(ExamAnswerDO.class, ExamAnswerDO::getId, ExamAnswerQuestionDO::getAnswerId)
                .eq(ExamAnswerQuestionDO::getExaminationId, examinationId)
                .eq(ExamAnswerDO::getStatus, answerStatus)
                .groupBy(ExamAnswerQuestionDO::getQuestionId, ExamAnswerQuestionDO::getQuestionType,
                        ExamAnswerQuestionDO::getResult));
    }

}
