package cn.iocoder.yudao.module.lms.dal.mysql.course;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryListReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 课程分类 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCategoryMapper extends BaseMapperX<LmsCategoryDO> {

    default List<LmsCategoryDO> selectList(LmsCategoryListReqVO reqVO) {
        return selectList(new LambdaQueryWrapperX<LmsCategoryDO>()
                .likeIfPresent(LmsCategoryDO::getName, reqVO.getName())
                .eqIfPresent(LmsCategoryDO::getStatus, reqVO.getStatus())
                .orderByAsc(LmsCategoryDO::getSort)
                .orderByAsc(LmsCategoryDO::getId));
    }

    default LmsCategoryDO selectByParentIdAndName(Long parentId, String name) {
        return selectOne(LmsCategoryDO::getParentId, parentId, LmsCategoryDO::getName, name);
    }

    default List<LmsCategoryDO> selectListByParentIds(Collection<Long> parentIds) {
        return selectList(LmsCategoryDO::getParentId, parentIds);
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(LmsCategoryDO::getParentId, parentId);
    }

}
