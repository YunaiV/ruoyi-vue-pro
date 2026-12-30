package cn.iocoder.yudao.module.exam.dal.mysql.question;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试试题 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamQuestionMapper extends BaseMapperX<ExamQuestionDO> {

    default PageResult<ExamQuestionDO> selectPage(ExamQuestionPageReqVO reqVO, Collection<Long> knowledgeIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ExamQuestionDO>()
                .eqIfPresent(ExamQuestionDO::getBankId, reqVO.getBankId())
                .likeIfPresent(ExamQuestionDO::getStem, reqVO.getStem())
                .eqIfPresent(ExamQuestionDO::getType, reqVO.getType())
                .eqIfPresent(ExamQuestionDO::getDifficulty, reqVO.getDifficulty())
                .inIfPresent(ExamQuestionDO::getKnowledgeId, knowledgeIds)
                .eqIfPresent(ExamQuestionDO::getStatus, reqVO.getStatus())
                .orderByDesc(ExamQuestionDO::getId));
    }

    /**
     * 查询题库的题干，用于导入时按题干查重
     *
     * @param bankId 题库编号
     * @return 试题列表，只包含编号、题干
     */
    default List<ExamQuestionDO> selectStemListByBankId(Long bankId) {
        return selectList(new LambdaQueryWrapperX<ExamQuestionDO>()
                .select(ExamQuestionDO::getId, ExamQuestionDO::getStem)
                .eq(ExamQuestionDO::getBankId, bankId));
    }

    /**
     * 按编号批量查询试题基础归属信息，只包含编号、题库、题型与状态，避免高并发同步错题加载大文本字段
     *
     * @param ids 试题编号数组
     * @return 试题精简列表
     */
    default List<ExamQuestionDO> selectSimpleListByIds(Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<ExamQuestionDO>()
                .select(ExamQuestionDO::getId, ExamQuestionDO::getBankId, ExamQuestionDO::getType,
                        ExamQuestionDO::getStatus)
                .in(ExamQuestionDO::getId, ids));
    }

    /**
     * 查询抽题规则可以抽取的试题编号
     *
     * @param bankId 题库编号
     * @param type 题型
     * @param knowledgeIds 知识点编号数组；为空表示不限
     * @param difficulty 难度；为空表示不限
     * @return 试题列表，只包含编号
     */
    default List<ExamQuestionDO> selectIdListByRule(Long bankId, Integer type, Collection<Long> knowledgeIds,
                                                    Integer difficulty) {
        return selectList(new LambdaQueryWrapperX<ExamQuestionDO>()
                .inIfPresent(ExamQuestionDO::getKnowledgeId, knowledgeIds)
                .eqIfPresent(ExamQuestionDO::getDifficulty, difficulty)
                .eq(ExamQuestionDO::getBankId, bankId)
                .eq(ExamQuestionDO::getType, type)
                .eq(ExamQuestionDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .select(ExamQuestionDO::getId)
                .orderByAsc(ExamQuestionDO::getId));
    }

    /**
     * 查询题库的试题编号，用于刷题时确定题目顺序
     *
     * @param bankId 题库编号
     * @param status 状态
     * @return 试题列表，只包含编号
     */
    default List<ExamQuestionDO> selectIdListByBankIdAndStatus(Long bankId, Integer status) {
        return selectList(new LambdaQueryWrapperX<ExamQuestionDO>()
                .select(ExamQuestionDO::getId)
                .eq(ExamQuestionDO::getBankId, bankId)
                .eq(ExamQuestionDO::getStatus, status)
                .orderByAsc(ExamQuestionDO::getId));
    }

    default Long selectCountByBankId(Long bankId) {
        return selectCount(ExamQuestionDO::getBankId, bankId);
    }

    default int updateByIds(Collection<Long> ids, ExamQuestionDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ExamQuestionDO>()
                .in(ExamQuestionDO::getId, ids));
    }

    default Map<Long, Long> selectCountMapGroupByKnowledgeId(Collection<Long> knowledgeIds) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamQuestionDO>()
                .select("knowledge_id, COUNT(id) AS total_count")
                .in("knowledge_id", knowledgeIds)
                .groupBy("knowledge_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "knowledge_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Map<Long, Long> selectCountMapGroupByBankId(Collection<Long> bankIds, Integer status) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamQuestionDO>()
                .select("bank_id, COUNT(id) AS total_count")
                .in("bank_id", bankIds)
                .eq("status", status)
                .groupBy("bank_id"));
        return convertMap(result, row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default Map<Long, Map<Integer, Long>> selectCountMapGroupByBankIdAndType(Collection<Long> bankIds, Integer status) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamQuestionDO>()
                .select("bank_id, type, COUNT(id) AS total_count")
                .in("bank_id", bankIds)
                .eq("status", status)
                .groupBy("bank_id", "type"));
        Map<Long, Map<Integer, Long>> countMap = new HashMap<>();
        for (Map<String, Object> row : result) {
            countMap.computeIfAbsent(MapUtil.getLong(row, "bank_id"), id -> new HashMap<>())
                    .put(MapUtil.getInt(row, "type"), MapUtil.getLong(row, "total_count", 0L));
        }
        return countMap;
    }

}
