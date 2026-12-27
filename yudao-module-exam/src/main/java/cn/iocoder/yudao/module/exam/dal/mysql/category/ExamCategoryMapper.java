package cn.iocoder.yudao.module.exam.dal.mysql.category;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 考试分类 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ExamCategoryMapper extends BaseMapperX<ExamCategoryDO> {

    default List<ExamCategoryDO> selectListByType(Integer type) {
        return selectList(new LambdaQueryWrapperX<ExamCategoryDO>()
                .eqIfPresent(ExamCategoryDO::getType, type)
                .orderByAsc(ExamCategoryDO::getSort)
                .orderByAsc(ExamCategoryDO::getId));
    }

    default ExamCategoryDO selectByTypeAndParentIdAndName(Integer type, Long parentId, String name) {
        return selectOne(ExamCategoryDO::getType, type, ExamCategoryDO::getParentId, parentId,
                ExamCategoryDO::getName, name);
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(ExamCategoryDO::getParentId, parentId);
    }

}
