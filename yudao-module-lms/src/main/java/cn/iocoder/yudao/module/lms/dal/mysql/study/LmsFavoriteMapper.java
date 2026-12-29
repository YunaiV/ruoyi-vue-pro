package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 课程收藏 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsFavoriteMapper extends BaseMapperX<LmsFavoriteDO> {

    default LmsFavoriteDO selectByUserIdAndCourseId(Long userId, Long courseId) {
        return selectOne(LmsFavoriteDO::getUserId, userId, LmsFavoriteDO::getCourseId, courseId);
    }

    default List<LmsFavoriteDO> selectListByUserId(Long userId) {
        return selectList(LmsFavoriteDO::getUserId, userId);
    }

    default PageResult<LmsFavoriteDO> selectPageByUserId(PageParam pageParam, Long userId) {
        return selectPage(pageParam, new LambdaQueryWrapperX<LmsFavoriteDO>()
                .eq(LmsFavoriteDO::getUserId, userId)
                .orderByDesc(LmsFavoriteDO::getId));
    }

    default void deleteListByUserIdAndCourseId(Long userId, Long courseId) {
        delete(new LambdaQueryWrapperX<LmsFavoriteDO>()
                .eq(LmsFavoriteDO::getUserId, userId)
                .eq(LmsFavoriteDO::getCourseId, courseId));
    }

    default void deleteListByCourseId(Long courseId) {
        delete(LmsFavoriteDO::getCourseId, courseId);
    }

}
