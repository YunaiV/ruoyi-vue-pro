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
        return selectOne(SurveyPermissionDO::getSurveyId, surveyId, SurveyPermissionDO::getUserId, userId);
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
                .eq(SurveyPermissionDO::getUserId, userId));
    }

    default Long selectCountBySurveyIdAndUserIds(Long surveyId, Collection<Long> userIds) {
        return selectCount(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .in(SurveyPermissionDO::getUserId, userIds));
    }

    // TODO DONE @AI：不要物理删除；已改为逻辑删除并去除唯一索引，移除协作者直接使用 deleteById

    // TODO DONE @AI：不要物理删除；已改为逻辑删除并去除唯一索引
    default int deleteBySurveyIdAndUserId(Long surveyId, Long userId) {
        return delete(new LambdaQueryWrapperX<SurveyPermissionDO>()
                .eq(SurveyPermissionDO::getSurveyId, surveyId)
                .eq(SurveyPermissionDO::getUserId, userId));
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyPermissionDO::getSurveyId, surveyId);
    }

}
