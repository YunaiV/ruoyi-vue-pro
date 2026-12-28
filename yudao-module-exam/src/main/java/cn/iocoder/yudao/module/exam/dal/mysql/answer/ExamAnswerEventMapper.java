package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 答卷事件 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamAnswerEventMapper extends BaseMapperX<ExamAnswerEventDO> {

    default ExamAnswerEventDO selectByAnswerIdAndClientEventId(Long answerId, String clientEventId) {
        return selectOne(ExamAnswerEventDO::getAnswerId, answerId,
                ExamAnswerEventDO::getClientEventId, clientEventId);
    }

    default List<ExamAnswerEventDO> selectListByAnswerId(Long answerId) {
        return selectList(new LambdaQueryWrapperX<ExamAnswerEventDO>()
                .eq(ExamAnswerEventDO::getAnswerId, answerId)
                .orderByDesc(ExamAnswerEventDO::getId));
    }

    default List<ExamAnswerEventDO> selectListByAnswerIdAndEventTypes(Long answerId, Collection<Integer> eventTypes,
                                                                      int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<ExamAnswerEventDO>()
                .eq(ExamAnswerEventDO::getAnswerId, answerId)
                .in(ExamAnswerEventDO::getEventType, eventTypes)
                .orderByDesc(ExamAnswerEventDO::getId), limit);
    }

}
