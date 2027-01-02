package cn.iocoder.yudao.module.survey.dal.mysql.template;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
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
        LambdaQueryWrapperX<SurveyTemplateDO> wrapper = new LambdaQueryWrapperX<SurveyTemplateDO>()
                .eqIfPresent(SurveyTemplateDO::getType, reqVO.getType())
                .likeIfPresent(SurveyTemplateDO::getName, reqVO.getName())
                .eqIfPresent(SurveyTemplateDO::getCategory, reqVO.getCategory())
                .eqIfPresent(SurveyTemplateDO::getStatus, reqVO.getStatus());
        // 标签以逗号分隔保存，按完整的标签匹配，避免「满意」匹配到「满意度」
        if (StrUtil.isNotBlank(reqVO.getTag())) {
            wrapper.apply(MyBatisUtils.findInSet("tags"), reqVO.getTag().trim());
        }
        return selectPage(reqVO, wrapper
                .orderByAsc(SurveyTemplateDO::getSort)
                .orderByDesc(SurveyTemplateDO::getId));
    }

    /**
     * 查询模板的标签，只返回 tags
     */
    default List<SurveyTemplateDO> selectTagsListByTypeAndStatus(Integer type, Integer status) {
        LambdaQueryWrapperX<SurveyTemplateDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(SurveyTemplateDO::getTags);
        wrapper.eqIfPresent(SurveyTemplateDO::getType, type)
                .eqIfPresent(SurveyTemplateDO::getStatus, status);
        return selectList(wrapper);
    }

    default List<SurveyTemplateDO> selectListByTypeAndStatus(Integer type, Integer status, Integer limit) {
        return selectListLimitN(new LambdaQueryWrapperX<SurveyTemplateDO>()
                .eqIfPresent(SurveyTemplateDO::getType, type)
                .eq(SurveyTemplateDO::getStatus, status)
                .orderByAsc(SurveyTemplateDO::getSort)
                .orderByDesc(SurveyTemplateDO::getId), limit);
    }

}
