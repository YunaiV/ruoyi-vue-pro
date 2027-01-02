package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.SurveyRespondentPageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentFillStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils.WECHAT_KEY_PREFIX;

/**
 * 问卷填报对象 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyRespondentMapper extends BaseMapperX<SurveyRespondentDO> {

    default PageResult<SurveyRespondentDO> selectPage(SurveyRespondentPageReqVO reqVO, Integer source,
                                                      Collection<Long> userIds) {
        return selectPage(reqVO, buildQueryWrapper(reqVO, source, userIds));
    }

    /**
     * 查询符合条件的全部填报对象，顺序同分页
     */
    default List<SurveyRespondentDO> selectList(SurveyRespondentPageReqVO reqVO, Integer source,
                                                Collection<Long> userIds) {
        return selectList(buildQueryWrapper(reqVO, source, userIds));
    }

    /**
     * 拼接查询条件；「未填写」「暂存中」「已访问」都是没有提交过，由调用方按暂存草稿与首次访问时间区分
     */
    static LambdaQueryWrapperX<SurveyRespondentDO> buildQueryWrapper(SurveyRespondentPageReqVO reqVO, Integer source,
                                                                     Collection<Long> userIds) {
        LambdaQueryWrapperX<SurveyRespondentDO> wrapper = new LambdaQueryWrapperX<SurveyRespondentDO>()
                .eq(SurveyRespondentDO::getSurveyId, reqVO.getSurveyId())
                .eq(SurveyRespondentDO::getType, reqVO.getType())
                .eqIfPresent(SurveyRespondentDO::getSource, source)
                .inIfPresent(SurveyRespondentDO::getUserId, userIds);
        // 微信用户的历史数据，类型为外部白名单，需要排除
        wrapper.notLikeRight(SurveyRespondentTypeEnum.EXTERNAL.getType().equals(reqVO.getType()),
                SurveyRespondentDO::getExtKey, WECHAT_KEY_PREFIX);
        if (reqVO.getFilled() != null) {
            wrapper.gt(reqVO.getFilled(), SurveyRespondentDO::getSubmitCount, 0)
                    .eq(!reqVO.getFilled(), SurveyRespondentDO::getSubmitCount, 0);
        }
        if (reqVO.getFillStatus() != null) {
            boolean filled = SurveyRespondentFillStatusEnum.FILLED.getStatus().equals(reqVO.getFillStatus());
            wrapper.gt(filled, SurveyRespondentDO::getSubmitCount, 0)
                    .eq(!filled, SurveyRespondentDO::getSubmitCount, 0);
        }
        if (userIds == null && StrUtil.isNotBlank(reqVO.getKeyword())) {
            wrapper.and(w -> w.like(SurveyRespondentDO::getExtName, reqVO.getKeyword())
                    .or().like(SurveyRespondentDO::getExtEmail, reqVO.getKeyword())
                    .or().eq(SurveyRespondentDO::getExtKey, reqVO.getKeyword()));
        }
        wrapper.orderByDesc(SurveyRespondentDO::getId);
        return wrapper;
    }

    default SurveyRespondentDO selectBySurveyIdAndUserId(Long surveyId, Long userId) {
        return selectOne(SurveyRespondentDO::getSurveyId, surveyId, SurveyRespondentDO::getUserId, userId);
    }

    default SurveyRespondentDO selectBySurveyIdAndExtKey(Long surveyId, String extKey) {
        return selectOne(SurveyRespondentDO::getSurveyId, surveyId, SurveyRespondentDO::getExtKey, extKey);
    }

    default List<SurveyRespondentDO> selectListBySurveyIdAndType(Long surveyId, Integer type, Integer source) {
        return selectList(new LambdaQueryWrapperX<SurveyRespondentDO>()
                .eq(SurveyRespondentDO::getSurveyId, surveyId)
                .eq(SurveyRespondentDO::getType, type)
                .eqIfPresent(SurveyRespondentDO::getSource, source));
    }

    /**
     * 统计问卷某类、某来源的填报对象数
     *
     * @param filledOnly 是否只统计提交过的对象
     */
    default Long selectCountBySurveyIdAndType(Long surveyId, Integer type, Integer source, boolean filledOnly) {
        return selectCount(new LambdaQueryWrapperX<SurveyRespondentDO>()
                .eq(SurveyRespondentDO::getSurveyId, surveyId)
                .eq(SurveyRespondentDO::getType, type)
                .eq(SurveyRespondentDO::getSource, source)
                .gt(filledOnly, SurveyRespondentDO::getSubmitCount, 0));
    }

    /**
     * 记录首次访问表单的时间，已经记录过时影响 0 行
     *
     * 不传实体，避免自动填充更新人与更新时间
     */
    default int updateVisitedTimeById(Long id, LocalDateTime visitedTime) {
        return update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .set(SurveyRespondentDO::getVisitedTime, visitedTime)
                .eq(SurveyRespondentDO::getId, id)
                .isNull(SurveyRespondentDO::getVisitedTime));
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
        return update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .setIncrBy(SurveyRespondentDO::getSubmitCount, 1)
                .set(SurveyRespondentDO::getLastSubmitTime, submitTime)
                .eq(SurveyRespondentDO::getId, id)
                .eq(source != null, SurveyRespondentDO::getSource, source)
                .lt(limit != null, SurveyRespondentDO::getSubmitCount, limit));
    }

    /**
     * 恢复答卷时重新登记次数，不改变最后提交时间
     */
    default int updateSubmitCountForRestore(Long id, Integer limit) {
        return update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .setIncrBy(SurveyRespondentDO::getSubmitCount, 1)
                .eq(SurveyRespondentDO::getId, id)
                .lt(limit != null, SurveyRespondentDO::getSubmitCount, limit));
    }

    default int updateSubmitCountDecr(Long id) {
        return update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .setDecrBy(SurveyRespondentDO::getSubmitCount, 1)
                .eq(SurveyRespondentDO::getId, id)
                .gt(SurveyRespondentDO::getSubmitCount, 0));
    }

    default int updateListSourceBySurveyIdAndIds(Long surveyId, Collection<Long> ids, Integer source) {
        return update(new SurveyRespondentDO().setSource(source), new LambdaUpdateWrapper<SurveyRespondentDO>()
                .eq(SurveyRespondentDO::getSurveyId, surveyId)
                .in(SurveyRespondentDO::getId, ids));
    }

    /**
     * 删除从未提交过的填报对象
     */
    default int deleteListBySurveyIdAndIdsAndSubmitCountZero(Long surveyId, Collection<Long> ids) {
        return delete(new LambdaQueryWrapperX<SurveyRespondentDO>()
                .eq(SurveyRespondentDO::getSurveyId, surveyId)
                .eq(SurveyRespondentDO::getSubmitCount, 0)
                .in(SurveyRespondentDO::getId, ids));
    }

    /**
     * 更新外部对象的资料与来源；姓名、邮箱允许清空，且不影响已提交次数
     */
    default int updateExternalById(SurveyRespondentDO respondent) {
        return update(new LambdaUpdateWrapper<SurveyRespondentDO>()
                .set(SurveyRespondentDO::getExtKey, respondent.getExtKey())
                .set(SurveyRespondentDO::getExtName, respondent.getExtName())
                .set(SurveyRespondentDO::getExtEmail, respondent.getExtEmail())
                .set(SurveyRespondentDO::getSource, respondent.getSource())
                .eq(SurveyRespondentDO::getId, respondent.getId()));
    }

    /**
     * 更新外部对象的资料，不改变来源与已提交次数；姓名、邮箱允许清空
     *
     * @param respondent 填报对象；凭证为空时不更新
     * @param source 要求的来源，为空表示不限
     * @return 影响行数；对象已被删除或来源不符时为 0
     */
    default int updateExternalByIdAndSource(SurveyRespondentDO respondent, Integer source) {
        SurveyRespondentDO updateObj = new SurveyRespondentDO().setExtKey(respondent.getExtKey());
        return update(updateObj, new LambdaUpdateWrapper<SurveyRespondentDO>()
                .set(SurveyRespondentDO::getExtName, respondent.getExtName(), JDBC_TYPE_VARCHAR)
                .set(SurveyRespondentDO::getExtEmail, respondent.getExtEmail(), JDBC_TYPE_VARCHAR)
                .eq(SurveyRespondentDO::getId, respondent.getId())
                .eq(source != null, SurveyRespondentDO::getSource, source));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyRespondentDO::getSurveyId, surveyId);
    }

}
