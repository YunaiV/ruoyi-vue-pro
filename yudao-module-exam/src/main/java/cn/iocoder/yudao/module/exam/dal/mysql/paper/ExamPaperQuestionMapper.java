package cn.iocoder.yudao.module.exam.dal.mysql.paper;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 试卷试题 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamPaperQuestionMapper extends BaseMapperX<ExamPaperQuestionDO> {

    /**
     * 固定题的规则编号
     */
    // TODO @AI：这个是不是应该拿到 DO 里噢？
    Long RULE_ID_FIXED = 0L;

    // TODO @AI：ExamPaperQuestionDO::getRuleId, RULE_ID_FIXED 应该增加一个条件呀；
    default List<ExamPaperQuestionDO> selectFixedListByPaperId(Long paperId) {
        return selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .eq(ExamPaperQuestionDO::getPaperId, paperId)
                .eq(ExamPaperQuestionDO::getRuleId, RULE_ID_FIXED)
                .orderByAsc(ExamPaperQuestionDO::getSort)
                .orderByAsc(ExamPaperQuestionDO::getId));
    }

    // TODO @AI：非必要的情况下，是不是都全部查询，service 自己处理；TODO agents md 也加下；
    default List<Long> selectPaperIdListByQuestionIds(Collection<Long> questionIds) {
        return convertList(selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .select(ExamPaperQuestionDO::getPaperId)
                .in(ExamPaperQuestionDO::getQuestionId, questionIds)
                .groupBy(ExamPaperQuestionDO::getPaperId)), ExamPaperQuestionDO::getPaperId);
    }

    default List<ExamPaperQuestionDO> selectListByPaperIdAndQuestionIds(Long paperId,
                                                                        Collection<Long> questionIds) {
        return selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .eq(ExamPaperQuestionDO::getPaperId, paperId)
                .in(ExamPaperQuestionDO::getQuestionId, questionIds));
    }

    default void updateScoreRuleNullByIds(Collection<Long> ids) {
        // TODO @AI：mapper 不做判空；agents md 里有的把。
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        update(null, new LambdaUpdateWrapper<ExamPaperQuestionDO>()
                .in(ExamPaperQuestionDO::getId, ids)
                .set(ExamPaperQuestionDO::getScoreRule, null, JDBC_TYPE_VARCHAR));
    }

    /**
     * 物理删除试卷的试题：保存组卷时整体重建
     *
     * 不使用逻辑删除：唯一索引 uk_tenant_paper_q 不含 deleted 字段，逻辑删除的记录会与重建的记录冲突
     *
     * @param paperId 试卷编号
     */
    // TODO @AI：这个不用分配吧？另外，mapper 不应该做类似的逻辑吧？？？
    default void deleteListByPaperId(Long paperId) {
        // 先查询，再按编号分批删除。直接按试卷删除时，如果没有数据，MySQL 会持有间隙锁，多人同时组卷会死锁
        List<ExamPaperQuestionDO> list = selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .select(ExamPaperQuestionDO::getId).eq(ExamPaperQuestionDO::getPaperId, paperId));
        for (List<ExamPaperQuestionDO> batch : CollUtil.split(list, 500)) {
            deleteByIdsPhysical(convertList(batch, ExamPaperQuestionDO::getId));
        }
    }

    // TODO @AI：为什么会有物理已删除噢？逻辑删除；去掉唯一索引噢；agents md 里加下，我们非必要的情况下，都于鏊逻辑删除；
    @Delete("<script>DELETE FROM exam_paper_question WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteByIdsPhysical(@Param("ids") Collection<Long> ids);

}
