package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 问卷名额配额 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyOptionQuotaMapper extends BaseMapperX<SurveyOptionQuotaDO> {

    default List<SurveyOptionQuotaDO> selectListBySurveyId(Long surveyId, String questionKey) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eqIfPresent(SurveyOptionQuotaDO::getQuestionKey, questionKey)
                .orderByAsc(SurveyOptionQuotaDO::getQuestionKey)
                .orderByAsc(SurveyOptionQuotaDO::getItemKey));
    }

    default List<SurveyOptionQuotaDO> selectListBySurveyIdAndQuestionKeysAndItemKeys(
            Long surveyId, Collection<String> questionKeys, Collection<String> itemKeys) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .in(SurveyOptionQuotaDO::getQuestionKey, questionKeys)
                .in(SurveyOptionQuotaDO::getItemKey, itemKeys));
    }

    default List<SurveyOptionQuotaDO> selectListBySurveyIdAndType(Long surveyId, Integer type) {
        return selectList(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getType, type));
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
     * 占用 1 个名额，仅未满时更新
     */
    default int updateUsedCountIncr(Long surveyId, String questionKey, String itemKey) {
        return update(new LambdaUpdateWrapper<SurveyOptionQuotaDO>()
                .setIncrBy(SurveyOptionQuotaDO::getUsedCount, 1)
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getQuestionKey, questionKey)
                .eq(SurveyOptionQuotaDO::getItemKey, itemKey)
                .apply("used_count < limit_count"));
    }

    /**
     * 释放 1 个名额，仅已占用数大于 0 时更新
     */
    default int updateUsedCountDecr(Long surveyId, String questionKey, String itemKey) {
        return update(new LambdaUpdateWrapper<SurveyOptionQuotaDO>()
                .setDecrBy(SurveyOptionQuotaDO::getUsedCount, 1)
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getQuestionKey, questionKey)
                .eq(SurveyOptionQuotaDO::getItemKey, itemKey)
                .gt(SurveyOptionQuotaDO::getUsedCount, 0));
    }

    // TODO DONE @AI：可以通过方法，不要通过 xml 么？；已改为 LambdaUpdateWrapper 的 default 方法
    default int updateUsedCountById(Long id, Integer usedCount) {
        SurveyOptionQuotaDO updateObj = new SurveyOptionQuotaDO().setUsedCount(usedCount);
        return update(updateObj, new LambdaUpdateWrapper<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getId, id));
    }

    /**
     * 调整上限，仅上限不小于已占用数时更新；满额策略为空时不修改
     */
    default int updateLimitCountById(Long id, Integer limitCount, Integer fullStrategy) {
        SurveyOptionQuotaDO updateObj = new SurveyOptionQuotaDO().setLimitCount(limitCount).setFullStrategy(fullStrategy);
        return update(updateObj, new LambdaUpdateWrapper<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getId, id)
                .le(SurveyOptionQuotaDO::getUsedCount, limitCount));
    }

    default int deleteByIdAndSurveyIdAndUsedCount(Long id, Long surveyId, Integer usedCount) {
        return delete(new LambdaQueryWrapperX<SurveyOptionQuotaDO>()
                .eq(SurveyOptionQuotaDO::getId, id)
                .eq(SurveyOptionQuotaDO::getSurveyId, surveyId)
                .eq(SurveyOptionQuotaDO::getUsedCount, usedCount));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyOptionQuotaDO::getSurveyId, surveyId);
    }

}
