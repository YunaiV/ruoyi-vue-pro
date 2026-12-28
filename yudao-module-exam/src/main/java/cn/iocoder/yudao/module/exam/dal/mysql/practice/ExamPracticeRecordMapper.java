package cn.iocoder.yudao.module.exam.dal.mysql.practice;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.CaseInsensitiveResultMap;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPracticeStatRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamPracticeRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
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
     * 查询用户在每个题库中，当前仍启用且练习过的试题数；重复练习只计 1 次
     */
    // TODO @AI：尽量不写这种注解 sql；
    @Select("SELECT q.bank_id AS bank_id, COUNT(DISTINCT r.question_id) AS total_count"
            + " FROM exam_practice_record r"
            + " INNER JOIN exam_question q ON q.id = r.question_id"
            + " WHERE r.user_id = #{userId} AND r.deleted = #{deleted}"
            + " AND q.deleted = #{deleted} AND q.status = 0"
            + " GROUP BY q.bank_id")
    @ResultMap(CaseInsensitiveResultMap.RESULT_MAP_ID)
    List<Map<String, Object>> selectQuestionCountListGroupByBankId(@Param("userId") Long userId,
                                                                   @Param("deleted") Boolean deleted);

    default Map<Long, Long> selectQuestionCountMapGroupByBankId(Long userId, Boolean deleted) {
        return convertMap(selectQuestionCountListGroupByBankId(userId, deleted),
                row -> MapUtil.getLong(row, "bank_id"),
                row -> MapUtil.getLong(row, "total_count", 0L));
    }

    /**
     * 查询用户全部有刷题记录的日期（不限 90 天窗口，用于计算连续打卡天数）
     */
    // TODO @AI：尽量不写这种注解 sql；
    @Select("SELECT DISTINCT CAST(create_time AS DATE) FROM exam_practice_record"
            + " WHERE user_id = #{userId} AND deleted = #{deleted}")
    List<LocalDate> selectPracticeDateList(@Param("userId") Long userId,
                                           @Param("deleted") Boolean deleted);

    /**
     * 按日期查询用户的刷题数
     */
    // TODO @AI：尽量不写这种注解 sql；
    @Select("SELECT CAST(create_time AS DATE) AS date, COUNT(*) AS count FROM exam_practice_record"
            + " WHERE user_id = #{userId} AND create_time >= #{beginTime} AND deleted = #{deleted}"
            + " GROUP BY CAST(create_time AS DATE)")
    List<ExamPracticeStatRespVO.Day> selectDailyStatList(@Param("userId") Long userId,
                                                         @Param("beginTime") LocalDateTime beginTime,
                                                         @Param("deleted") Boolean deleted);

    default int updateResultByIdAndResult(Long id, Integer oldResult, Integer newResult) {
        return update(new ExamPracticeRecordDO().setResult(newResult),
                new LambdaUpdateWrapper<ExamPracticeRecordDO>()
                        .eq(ExamPracticeRecordDO::getId, id).eq(ExamPracticeRecordDO::getResult, oldResult));
    }

}
