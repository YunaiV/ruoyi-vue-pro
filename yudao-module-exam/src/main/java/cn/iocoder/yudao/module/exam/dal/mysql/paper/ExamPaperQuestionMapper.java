package cn.iocoder.yudao.module.exam.dal.mysql.paper;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 试卷试题 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamPaperQuestionMapper extends BaseMapperX<ExamPaperQuestionDO> {

    default List<ExamPaperQuestionDO> selectListByPaperIdAndRuleId(Long paperId, Long ruleId) {
        return selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .eq(ExamPaperQuestionDO::getPaperId, paperId)
                .eq(ExamPaperQuestionDO::getRuleId, ruleId)
                .orderByAsc(ExamPaperQuestionDO::getSort)
                .orderByAsc(ExamPaperQuestionDO::getId));
    }

    /**
     * 查询使用指定试题的试卷数；同一份试卷只计 1 次
     */
    default Long selectPaperCountByQuestionId(Long questionId) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamPaperQuestionDO>()
                .select("COUNT(DISTINCT paper_id) AS total_count")
                .eq("question_id", questionId));
        return MapUtil.getLong(CollUtil.getFirst(result), "total_count", 0L);
    }

    default List<ExamPaperQuestionDO> selectListByPaperIdAndQuestionIds(Long paperId,
                                                                        Collection<Long> questionIds) {
        return selectList(new LambdaQueryWrapperX<ExamPaperQuestionDO>()
                .eq(ExamPaperQuestionDO::getPaperId, paperId)
                .in(ExamPaperQuestionDO::getQuestionId, questionIds));
    }

    default int deleteListByPaperId(Long paperId) {
        return delete(ExamPaperQuestionDO::getPaperId, paperId);
    }

}
