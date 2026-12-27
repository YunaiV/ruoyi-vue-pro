package cn.iocoder.yudao.module.survey.dal.mysql.group;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 问卷个人分组 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface SurveyGroupMapper extends BaseMapperX<SurveyGroupDO> {

    default List<SurveyGroupDO> selectListByCreator(String creator) {
        return selectList(new LambdaQueryWrapperX<SurveyGroupDO>()
                .eq(SurveyGroupDO::getCreator, creator)
                .orderByAsc(SurveyGroupDO::getSort)
                .orderByAsc(SurveyGroupDO::getId));
    }

    default SurveyGroupDO selectByCreatorAndParentIdAndName(String creator, Long parentId, String name) {
        return selectFirstOne(SurveyGroupDO::getCreator, creator,
                SurveyGroupDO::getParentId, parentId, SurveyGroupDO::getName, name);
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(SurveyGroupDO::getParentId, parentId);
    }

}
