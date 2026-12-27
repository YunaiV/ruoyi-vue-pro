package cn.iocoder.yudao.module.survey.dal.mysql.group;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupListReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 问卷分组 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyGroupMapper extends BaseMapperX<SurveyGroupDO> {

    default List<SurveyGroupDO> selectList(SurveyGroupListReqVO listReqVO) {
        return selectList(new LambdaQueryWrapperX<SurveyGroupDO>()
                .likeIfPresent(SurveyGroupDO::getName, listReqVO.getName())
                .orderByAsc(SurveyGroupDO::getSort)
                .orderByAsc(SurveyGroupDO::getId));
    }

    default SurveyGroupDO selectByParentIdAndName(Long parentId, String name) {
        return selectFirstOne(SurveyGroupDO::getParentId, parentId, SurveyGroupDO::getName, name);
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(SurveyGroupDO::getParentId, parentId);
    }

}
