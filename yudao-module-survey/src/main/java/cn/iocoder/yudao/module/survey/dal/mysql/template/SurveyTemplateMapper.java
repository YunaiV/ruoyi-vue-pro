package cn.iocoder.yudao.module.survey.dal.mysql.template;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.template.vo.SurveyTemplatePageReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.template.SurveyTemplateDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 问卷模板 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyTemplateMapper extends BaseMapperX<SurveyTemplateDO> {

    default PageResult<SurveyTemplateDO> selectPage(SurveyTemplatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SurveyTemplateDO>()
                .eqIfPresent(SurveyTemplateDO::getType, reqVO.getType())
                .likeIfPresent(SurveyTemplateDO::getName, reqVO.getName())
                .eqIfPresent(SurveyTemplateDO::getCategory, reqVO.getCategory())
                .eqIfPresent(SurveyTemplateDO::getStatus, reqVO.getStatus())
                .orderByAsc(SurveyTemplateDO::getSort)
                .orderByDesc(SurveyTemplateDO::getId));
    }

    default List<SurveyTemplateDO> selectListByTypeAndStatus(Integer type, Integer status, Integer limit) {
        return selectListLimitN(new LambdaQueryWrapperX<SurveyTemplateDO>()
                .eqIfPresent(SurveyTemplateDO::getType, type)
                .eq(SurveyTemplateDO::getStatus, status)
                .orderByAsc(SurveyTemplateDO::getSort)
                .orderByDesc(SurveyTemplateDO::getId), limit);
    }

}
