package cn.iocoder.yudao.module.exam.dal.mysql.paper;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperRuleDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 试卷随机抽题规则 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamPaperRuleMapper extends BaseMapperX<ExamPaperRuleDO> {

    default List<ExamPaperRuleDO> selectListByPaperId(Long paperId) {
        return selectList(new LambdaQueryWrapperX<ExamPaperRuleDO>()
                .eq(ExamPaperRuleDO::getPaperId, paperId)
                .orderByAsc(ExamPaperRuleDO::getSort)
                .orderByAsc(ExamPaperRuleDO::getId));
    }

    default Long selectCountByBankId(Long bankId) {
        return selectCount(ExamPaperRuleDO::getBankId, bankId);
    }

    default Map<Long, Long> selectCountMapGroupByKnowledgeId(Collection<Long> knowledgeIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamPaperRuleDO>()
                .select("knowledge_id, COUNT(id) AS total_count")
                .in("knowledge_id", knowledgeIds)
                .groupBy("knowledge_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "knowledge_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default int deleteListByPaperId(Long paperId) {
        return delete(ExamPaperRuleDO::getPaperId, paperId);
    }

}
