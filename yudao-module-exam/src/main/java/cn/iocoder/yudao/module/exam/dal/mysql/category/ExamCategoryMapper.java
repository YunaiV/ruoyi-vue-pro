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

    default List<ExamCategoryDO> selectListByTypeForUpdate(Integer type) {
        return selectListForUpdate(new LambdaQueryWrapperX<ExamCategoryDO>()
                .eq(ExamCategoryDO::getType, type)
                .orderByAsc(ExamCategoryDO::getId));
    }

}
