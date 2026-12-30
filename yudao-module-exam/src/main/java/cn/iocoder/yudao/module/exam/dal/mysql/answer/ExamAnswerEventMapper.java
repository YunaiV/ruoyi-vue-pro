package cn.iocoder.yudao.module.exam.dal.mysql.answer;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 答卷事件 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamAnswerEventMapper extends BaseMapperX<ExamAnswerEventDO> {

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

    default PageResult<ExamAnswerEventDO> selectPageByEventTypes(ExamCheatEventPageReqVO reqVO,
                                                                 Collection<Integer> eventTypes) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamAnswerEventDO>()
                .eq(ExamAnswerEventDO::getExaminationId, reqVO.getExaminationId())
                .eqIfPresent(ExamAnswerEventDO::getEventType, reqVO.getEventType())
                .in(ExamAnswerEventDO::getEventType, eventTypes)
                .orderByDesc(ExamAnswerEventDO::getCreateTime)
                .orderByDesc(ExamAnswerEventDO::getId));
    }

    default Map<Integer, Long> selectCountMapGroupByEventType(Long examinationId) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamAnswerEventDO>()
                .select("event_type, COUNT(id) AS total_count")
                .eq("examination_id", examinationId)
                .groupBy("event_type"));
        return convertMap(result, row -> MapUtil.getInt(row, "event_type"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

}
