package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 问卷填报对象 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyTargetMapper extends BaseMapperX<SurveyTargetDO> {

    default PageResult<SurveyTargetDO> selectPage(SurveyTargetPageReqVO reqVO, Integer source,
                                                  Collection<Long> userIds) {
        LambdaQueryWrapperX<SurveyTargetDO> wrapper = new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, reqVO.getSurveyId())
                .eq(SurveyTargetDO::getTargetType, reqVO.getTargetType())
                .eqIfPresent(SurveyTargetDO::getSource, source)
                .inIfPresent(SurveyTargetDO::getUserId, userIds);
        if (reqVO.getFilled() != null) {
            wrapper.gt(reqVO.getFilled(), SurveyTargetDO::getSubmitCount, 0)
                    .eq(!reqVO.getFilled(), SurveyTargetDO::getSubmitCount, 0);
        }
        if (userIds == null && StrUtil.isNotBlank(reqVO.getKeyword())) {
            wrapper.and(w -> w.like(SurveyTargetDO::getExtName, reqVO.getKeyword())
                    .or().like(SurveyTargetDO::getExtEmail, reqVO.getKeyword())
                    .or().eq(SurveyTargetDO::getExtKey, reqVO.getKeyword()));
        }
        wrapper.orderByDesc(SurveyTargetDO::getId);
        return selectPage(reqVO, wrapper);
    }

    default SurveyTargetDO selectBySurveyIdAndUserId(Long surveyId, Long userId) {
        return selectOne(SurveyTargetDO::getSurveyId, surveyId, SurveyTargetDO::getUserId, userId);
    }

    default SurveyTargetDO selectBySurveyIdAndExtKey(Long surveyId, String extKey) {
        return selectOne(SurveyTargetDO::getSurveyId, surveyId, SurveyTargetDO::getExtKey, extKey);
    }

    default List<SurveyTargetDO> selectListBySurveyIdAndExtKeys(Long surveyId, Collection<String> extKeys) {
        return selectList(new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .in(SurveyTargetDO::getExtKey, extKeys));
    }

    default List<SurveyTargetDO> selectListBySurveyIdAndUserIds(Long surveyId, Collection<Long> userIds) {
        return selectList(new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .in(SurveyTargetDO::getUserId, userIds));
    }

    default List<SurveyTargetDO> selectListBySurveyIdAndTargetType(Long surveyId, Integer targetType, Integer source) {
        return selectList(new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .eq(SurveyTargetDO::getTargetType, targetType)
                .eqIfPresent(SurveyTargetDO::getSource, source));
    }

    /**
     * 统计问卷某类、某来源的填报对象数
     *
     * @param filledOnly 是否只统计提交过的对象
     */
    default Long selectCountBySurveyIdAndTargetType(Long surveyId, Integer targetType, Integer source,
                                                    boolean filledOnly) {
        return selectCount(new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .eq(SurveyTargetDO::getTargetType, targetType)
                .eq(SurveyTargetDO::getSource, source)
                .gt(filledOnly, SurveyTargetDO::getSubmitCount, 0));
    }

    /**
     * 登记 1 次提交；超出限次或对象已被移除时影响 0 行
     *
     * 不传实体，避免自动填充更新人与更新时间，暴露匿名问卷的提交人与提交时间
     *
     * @param source 要求的来源，为空表示不限
     * @param limit 每人限填次数，为空表示不限
     * @param submitTime 提交时间
     */
    default int updateSubmitCountIncr(Long id, Integer source, Integer limit, LocalDateTime submitTime) {
        return update(new LambdaUpdateWrapper<SurveyTargetDO>()
                .setIncrBy(SurveyTargetDO::getSubmitCount, 1)
                .set(SurveyTargetDO::getLastSubmitTime, submitTime)
                .eq(SurveyTargetDO::getId, id)
                .eq(source != null, SurveyTargetDO::getSource, source)
                .lt(limit != null, SurveyTargetDO::getSubmitCount, limit));
    }

    /**
     * 恢复答卷时重新登记次数，不改变最后提交时间
     */
    default int updateSubmitCountForRestore(Long id, Integer limit) {
        return update(new LambdaUpdateWrapper<SurveyTargetDO>()
                .setIncrBy(SurveyTargetDO::getSubmitCount, 1)
                .eq(SurveyTargetDO::getId, id)
                .lt(limit != null, SurveyTargetDO::getSubmitCount, limit));
    }

    default int updateSubmitCountDecr(Long id) {
        return update(new LambdaUpdateWrapper<SurveyTargetDO>()
                .setDecrBy(SurveyTargetDO::getSubmitCount, 1)
                .eq(SurveyTargetDO::getId, id)
                .gt(SurveyTargetDO::getSubmitCount, 0));
    }

    default int updateListSourceBySurveyIdAndIds(Long surveyId, Collection<Long> ids, Integer source) {
        return update(new SurveyTargetDO().setSource(source), new LambdaUpdateWrapper<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .in(SurveyTargetDO::getId, ids));
    }

    /**
     * 删除从未提交过的填报对象
     */
    default int deleteListBySurveyIdAndIdsAndSubmitCountZero(Long surveyId, Collection<Long> ids) {
        return delete(new LambdaQueryWrapperX<SurveyTargetDO>()
                .eq(SurveyTargetDO::getSurveyId, surveyId)
                .eq(SurveyTargetDO::getSubmitCount, 0)
                .in(SurveyTargetDO::getId, ids));
    }

    /**
     * 更新外部对象的资料与来源；姓名、邮箱允许清空，且不影响已提交次数
     */
    default int updateExternalById(SurveyTargetDO target) {
        return update(new LambdaUpdateWrapper<SurveyTargetDO>()
                .set(SurveyTargetDO::getExtKey, target.getExtKey())
                .set(SurveyTargetDO::getExtName, target.getExtName())
                .set(SurveyTargetDO::getExtEmail, target.getExtEmail())
                .set(SurveyTargetDO::getSource, target.getSource())
                .eq(SurveyTargetDO::getId, target.getId()));
    }

    /**
     * 更新外部对象的资料，不改变来源与已提交次数；姓名、邮箱允许清空
     *
     * @param target 填报对象；凭证为空时不更新
     * @param source 要求的来源，为空表示不限
     * @return 影响行数；对象已被删除或来源不符时为 0
     */
    default int updateExternalByIdAndSource(SurveyTargetDO target, Integer source) {
        SurveyTargetDO updateObj = new SurveyTargetDO().setExtKey(target.getExtKey());
        return update(updateObj, new LambdaUpdateWrapper<SurveyTargetDO>()
                .set(SurveyTargetDO::getExtName, target.getExtName(), JDBC_TYPE_VARCHAR)
                .set(SurveyTargetDO::getExtEmail, target.getExtEmail(), JDBC_TYPE_VARCHAR)
                .eq(SurveyTargetDO::getId, target.getId())
                .eq(source != null, SurveyTargetDO::getSource, source));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyTargetDO::getSurveyId, surveyId);
    }

}
