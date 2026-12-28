package cn.iocoder.yudao.module.survey.dal.mysql.survey;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * 问卷发布版本 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyVersionMapper extends BaseMapperX<SurveyVersionDO> {

    default SurveyVersionDO selectBySurveyIdAndVersion(Long surveyId, Integer version) {
        return selectOne(SurveyVersionDO::getSurveyId, surveyId, SurveyVersionDO::getVersion, version);
    }

    /**
     * 查询问卷的版本列表，按版本号倒序，不含 content 大字段
     */
    default List<SurveyVersionDO> selectListBySurveyId(Long surveyId) {
        return selectList(new LambdaQueryWrapperX<SurveyVersionDO>()
                .eq(SurveyVersionDO::getSurveyId, surveyId)
                .orderByDesc(SurveyVersionDO::getVersion)
                .select(SurveyVersionDO.class, field -> ObjUtil.notEqual(field.getProperty(), "content")));
    }

    default List<SurveyVersionDO> selectListBySurveyIdAndVersions(Long surveyId, Collection<Integer> versions) {
        return selectList(new LambdaQueryWrapperX<SurveyVersionDO>()
                .eq(SurveyVersionDO::getSurveyId, surveyId)
                .in(SurveyVersionDO::getVersion, versions));
    }

    default Integer selectMaxVersionBySurveyId(Long surveyId) {
        SurveyVersionDO version = selectFirstOne(new LambdaQueryWrapperX<SurveyVersionDO>()
                .select(SurveyVersionDO::getVersion)
                .eq(SurveyVersionDO::getSurveyId, surveyId)
                .orderByDesc(SurveyVersionDO::getVersion));
        return version != null ? version.getVersion() : null;
    }

    default int deleteListBySurveyId(Long surveyId) {
        return delete(SurveyVersionDO::getSurveyId, surveyId);
    }

}
