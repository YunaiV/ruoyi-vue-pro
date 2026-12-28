package cn.iocoder.yudao.module.exam.dal.mysql.paper;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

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

    default List<ExamPaperQuestionDO> selectListByQuestionIds(Collection<Long> questionIds) {
        return selectList(ExamPaperQuestionDO::getQuestionId, questionIds);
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
