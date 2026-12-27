package cn.iocoder.yudao.module.lms.dal.mysql.study;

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
        return selectFirstOne(LmsFavoriteDO::getUserId, userId, LmsFavoriteDO::getCourseId, courseId);
    }

    default List<LmsFavoriteDO> selectListByUserId(Long userId) {
        return selectList(LmsFavoriteDO::getUserId, userId);
    }

    default int deleteByUserIdAndCourseId(Long userId, Long courseId) {
        return delete(new LambdaQueryWrapperX<LmsFavoriteDO>()
                .eq(LmsFavoriteDO::getUserId, userId)
                .eq(LmsFavoriteDO::getCourseId, courseId));
    }

    default int deleteByCourseId(Long courseId) {
        return delete(LmsFavoriteDO::getCourseId, courseId);
    }

}
