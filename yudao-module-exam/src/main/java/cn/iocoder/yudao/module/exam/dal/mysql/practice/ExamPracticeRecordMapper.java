package cn.iocoder.yudao.module.exam.dal.mysql.practice;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamPracticeRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 刷题记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamPracticeRecordMapper extends BaseMapperX<ExamPracticeRecordDO> {

    default ExamPracticeRecordDO selectByUserIdAndGroupUuidAndQuestionId(Long userId, String groupUuid,
                                                                              Long questionId) {
        return selectOne(ExamPracticeRecordDO::getUserId, userId, ExamPracticeRecordDO::getGroupUuid, groupUuid,
                ExamPracticeRecordDO::getQuestionId, questionId);
    }

    default ExamPracticeRecordDO selectLastByUserIdAndBankIdAndMode(Long userId, Long bankId, Integer mode) {
        return selectFirstOne(new LambdaQueryWrapperX<ExamPracticeRecordDO>()
                .eq(ExamPracticeRecordDO::getUserId, userId)
                .eq(ExamPracticeRecordDO::getBankId, bankId)
                .eq(ExamPracticeRecordDO::getMode, mode)
                .orderByDesc(ExamPracticeRecordDO::getId));
    }

    default Map<Long, Map<Integer, Long>> selectCountMapGroupByBankIdAndResult(Long userId) {
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ExamPracticeRecordDO>()
                .select("bank_id, result, COUNT(id) AS total_count")
                .eq("user_id", userId)
                .groupBy("bank_id", "result"));
        Map<Long, Map<Integer, Long>> countMap = new HashMap<>();
        for (Map<String, Object> row : result) {
            countMap.computeIfAbsent(MapUtil.getLong(row, "bank_id"), id -> new HashMap<>())
                    .put(MapUtil.getInt(row, "result"), MapUtil.getLong(row, "total_count", 0L));
        }
        return countMap;
    }

    /**
     * 查询用户在每个题库中，练习过的指定状态的试题数；重复练习只计 1 次
     */
    // TODO DONE @AI：尽量不写这种注解 sql；
    default Map<Long, Long> selectQuestionCountMapGroupByBankId(Long userId, Integer questionStatus) {
        List<Map<String, Object>> result = selectJoinMaps(new MPJLambdaWrapper<ExamPracticeRecordDO>()
                .selectAs(ExamQuestionDO::getBankId, "bank_id")
                .select("COUNT(DISTINCT t.question_id) AS total_count")
                .innerJoin(ExamQuestionDO.class, ExamQuestionDO::getId, ExamPracticeRecordDO::getQuestionId)
                .eq(ExamPracticeRecordDO::getUserId, userId)
                .eq(ExamQuestionDO::getStatus, questionStatus)
                .groupBy(ExamQuestionDO::getBankId));
        return convertMap(result, row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    default int updateResultByIdAndResult(Long id, Integer oldResult, Integer newResult) {
        return update(new ExamPracticeRecordDO().setResult(newResult),
                new LambdaUpdateWrapper<ExamPracticeRecordDO>()
                        .eq(ExamPracticeRecordDO::getId, id).eq(ExamPracticeRecordDO::getResult, oldResult));
    }

}
