package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 问卷协作权限 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyPermissionMapper extends BaseMapperX<SurveyPermissionDO> {

    default SurveyPermissionDO selectBySurveyIdAndUserId(Long surveyId, Long userId) {
        return selectFirstOne(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .eq(SurveyPermissionDO::getUserId, userId)
                .orderByDesc(SurveyPermissionDO::getId));
    }

    default List<SurveyPermissionDO> selectListBySurveyId(Long surveyId) {
        return selectList(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .orderByAsc(SurveyPermissionDO::getId));
    }

    default List<SurveyPermissionDO> selectListByUserId(Long userId) {
        return selectList(SurveyPermissionDO::getUserId, userId);
    }

    default List<SurveyPermissionDO> selectListBySurveyIdsAndUserId(Collection<Long> surveyIds, Long userId) {
        return selectList(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .in(SurveyPermissionDO::getSurveyId, surveyIds)
                .eq(SurveyPermissionDO::getUserId, userId)
                .orderByDesc(SurveyPermissionDO::getId));
    }

    default Long selectCountBySurveyIdAndUserIds(Long surveyId, Collection<Long> userIds) {
        return selectCount(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .in(SurveyPermissionDO::getUserId, userIds));
    }

    default int deleteBySurveyIdAndUserId(Long surveyId, Long userId) {
        return delete(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .eq(SurveyPermissionDO::getUserId, userId));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyPermissionDO::getSurveyId, surveyId);
    }

}
