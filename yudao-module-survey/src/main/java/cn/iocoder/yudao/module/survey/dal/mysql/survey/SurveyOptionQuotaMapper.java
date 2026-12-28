package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * 问卷名额配额 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyOptionQuotaMapper extends BaseMapperX<SurveyOptionQuotaDO> {

    /**
     * 查询问卷的名额，按题目 Key、名额项 Key 排序
     */
    // TODO @AI：“查询问卷的名额，按题目 Key、名额项 Key 排序”是不是不用注释噢。
    default List<SurveyOptionQuotaDO> selectListBySurveyId(Long surveyId, String questionKey) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eqIfPresent(SurveyOptionQuotaDO::getQuestionKey, questionKey)
                .orderByAsc(SurveyOptionQuotaDO::getQuestionKey)
                .orderByAsc(SurveyOptionQuotaDO::getItemKey));
    }

    /**
     * 按题目 Key 与名额项 Key 的组合查询，结果可能包含未同时指定的组合，由调用方按两者匹配
     */
    // TODO @AI：“按题目 Key 与名额项 Key 的组合查询，结果可能包含未同时指定的组合，由调用方按两者匹配”是不是不用注释噢。只有类似 “查询已满且采用指定满额策略的名额”带了一些逻辑的，才需要注释噢；
    default List<SurveyOptionQuotaDO> selectListBySurveyIdAndQuestionKeysAndItemKeys(
            Long surveyId, Collection<String> questionKeys, Collection<String> itemKeys) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .in(SurveyOptionQuotaDO::getQuestionKey, questionKeys)
                .in(SurveyOptionQuotaDO::getItemKey, itemKeys));
    }

    /**
     * 查询已满且采用指定满额策略的名额
     */
    default List<SurveyOptionQuotaDO> selectListBySurveyIdAndFull(Long surveyId, Integer fullStrategy) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getFullStrategy, fullStrategy)
                .apply("used_count >= limit_count"));
    }

    default List<SurveyOptionQuotaDO> selectListBySurveyIdAndIds(Long surveyId, Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .in(SurveyOptionQuotaDO::getId, ids)
                .orderByAsc(SurveyOptionQuotaDO::getQuestionKey)
                .orderByAsc(SurveyOptionQuotaDO::getItemKey));
    }

    /**
     * 占用 1 个名额；已满或名额不存在时影响 0 行
     */
    // TODO @AI：可以通过方法，不要通过 xml 么？
    @Update("UPDATE survey_option_quota SET used_count = used_count + 1, update_time = update_time "
            + "WHERE survey_id = #{surveyId} AND question_key = #{questionKey} AND item_key = #{itemKey} "
            + "AND deleted = 0 AND used_count < limit_count")
    int updateUsedCountIncr(@Param("surveyId") Long surveyId, @Param("questionKey") String questionKey,
                            @Param("itemKey") String itemKey);

    /**
     * 释放 1 个名额；名额不存在或已为 0 时影响 0 行
     */
    // TODO @AI：可以通过方法，不要通过 xml 么？
    @Update("UPDATE survey_option_quota SET used_count = used_count - 1, update_time = update_time "
            + "WHERE survey_id = #{surveyId} AND question_key = #{questionKey} AND item_key = #{itemKey} "
            + "AND deleted = 0 AND used_count > 0")
    int updateUsedCountDecr(@Param("surveyId") Long surveyId, @Param("questionKey") String questionKey,
                            @Param("itemKey") String itemKey);

    /**
     * 校准已占用数，不改变更新时间
     */
    // TODO @AI：可以通过方法，不要通过 xml 么？
    @Update("UPDATE survey_option_quota SET used_count = #{usedCount}, update_time = update_time WHERE id = #{id}")
    int updateUsedCountById(@Param("id") Long id, @Param("usedCount") Integer usedCount);

    /**
     * 调整上限；上限小于已占用时影响 0 行
     */
    // TODO @AI：可以通过方法，不要通过 xml 么？
    @Update("<script>UPDATE survey_option_quota SET limit_count = #{limitCount}"
            + "<if test='fullStrategy != null'>, full_strategy = #{fullStrategy}</if>"
            + ", updater = #{updater} WHERE id = #{id} AND deleted = 0 AND used_count &lt;= #{limitCount}</script>")
    int updateLimitCountById(@Param("id") Long id, @Param("limitCount") Integer limitCount,
                             @Param("fullStrategy") Integer fullStrategy, @Param("updater") String updater);

    /**
     * 删除未被占用的名额；已占用时影响 0 行
     */
    // TODO @AI：“删除未被占用的名额；已占用时影响 0 行”是不是把 getUsedCount 作为条件传入噢；
    default int deleteByIdAndSurveyIdAndUsedCountZero(Long id, Long surveyId) {
        return delete(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getId, id)
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getUsedCount, 0));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyOptionQuotaDO::getSurveyId, surveyId);
    }

}
