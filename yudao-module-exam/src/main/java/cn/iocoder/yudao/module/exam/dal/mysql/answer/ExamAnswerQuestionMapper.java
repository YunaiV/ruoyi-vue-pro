package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamQuestionScoreStatRespBO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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

    /**
     * 未作答的存储内容，参见 ExamScoreEvaluator#normalizeAnswer 方法
     */
    // TODO @AI：DO 里弄。。。
    String EMPTY_ANSWER = "[]";

    default List<ExamAnswerQuestionDO> selectListByAnswerId(Long answerId) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerQuestionDO>()
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .orderByAsc(ExamAnswerQuestionDO::getSort));
    }

    /**
     * 查询答卷的试题列表，不包含快照
     *
     * @param answerId 答卷编号
     * @return 试题列表
     */
    // TODO @AI：直接都查询吧。除非有明确的性能损耗，不然我们都不知查询部分字段。agents md 里加下；
    default List<ExamAnswerQuestionDO> selectSimpleListByAnswerId(Long answerId) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerQuestionDO>()
                .select(ExamAnswerQuestionDO.class, field -> !"snapshot".equals(field.getProperty()))
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .orderByAsc(ExamAnswerQuestionDO::getSort));
    }

    // TODO @AI：直接都查询吧。除非有明确的性能损耗，不然我们都不知查询部分字段。agents md 里加下；
    /**
     * 按答卷与试题编号查询保存作答所需的精简字段，不含快照与判分详情
     *
     * @param answerId 答卷编号
     * @param ids 答卷试题编号集合
     * @return 精简试题列表
     */
    default List<ExamAnswerQuestionDO> selectSimpleListByAnswerIdAndIds(Long answerId, Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerQuestionDO>()
                .select(ExamAnswerQuestionDO::getId, ExamAnswerQuestionDO::getQuestionType,
                        ExamAnswerQuestionDO::getRevision, ExamAnswerQuestionDO::getUserAnswer,
                        ExamAnswerQuestionDO::getFlagged)
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .in(ExamAnswerQuestionDO::getId, ids));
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
     * 查询考试中的试题作答，只包含作答内容，用于统计选项分布
     */
    // TODO @AI：直接都查询吧。除非有明确的性能损耗，不然我们都不知查询部分字段。agents md 里加下；
    default List<ExamAnswerQuestionDO> selectUserAnswerListByExaminationIdAndQuestionIdAndStatus(
            Long examinationId, Long questionId, Integer answerStatus) {
        return selectJoinList(ExamAnswerQuestionDO.class, new MPJLambdaWrapper<ExamAnswerQuestionDO>()
                .select(ExamAnswerQuestionDO::getUserAnswer)
                .innerJoin(ExamAnswerDO.class, ExamAnswerDO::getId, ExamAnswerQuestionDO::getAnswerId)
                .eq(ExamAnswerQuestionDO::getExaminationId, examinationId)
                .eq(ExamAnswerQuestionDO::getQuestionId, questionId)
                .eq(ExamAnswerDO::getStatus, answerStatus));
    }

    default ExamAnswerQuestionDO selectFirstByExaminationIdAndQuestionId(Long examinationId, Long questionId) {
        return selectFirstOne(ExamAnswerQuestionDO::getExaminationId, examinationId,
                ExamAnswerQuestionDO::getQuestionId, questionId);
    }

    default ExamAnswerQuestionDO selectByAnswerIdAndQuestionId(Long answerId, Long questionId) {
        return selectOne(ExamAnswerQuestionDO::getAnswerId, answerId,
                ExamAnswerQuestionDO::getQuestionId, questionId);
    }

    /**
     * 保存作答：只接受序号更大的请求，避免旧请求覆盖新答案
     */
    default int updateAnswer(Long id, Long answerId, ExamAnswerQuestionDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamAnswerQuestionDO>()
                .eq(ExamAnswerQuestionDO::getId, id)
                .eq(ExamAnswerQuestionDO::getAnswerId, answerId)
                .lt(ExamAnswerQuestionDO::getRevision, updateObj.getRevision()));
    }

    default Map<Long, Long> selectAnsweredCountMapGroupByAnswerId(Collection<Long> answerIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamAnswerQuestionDO>()
                .select("answer_id, COUNT(id) AS total_count")
                .in("answer_id", answerIds)
                .isNotNull("user_answer")
                .ne("user_answer", EMPTY_ANSWER)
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
