package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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

    // TODO @AI：唯一，别的地方；
    /**
     * 物理删除收藏，避免逻辑删除的行占用唯一键
     *
     * @param userId   用户编号
     * @param courseId 课程编号
     * @return 删除的行数
     */
    @Delete("DELETE FROM lms_favorite WHERE user_id = #{userId} AND course_id = #{courseId}")
    int deletePhysicallyByUserIdAndCourseId(@Param("userId") Long userId, @Param("courseId") Long courseId);

    // TODO @AI：唯一，别的地方；
    /**
     * 物理删除课程的全部收藏
     *
     * @param courseId 课程编号
     * @return 删除的行数
     */
    @Delete("DELETE FROM lms_favorite WHERE course_id = #{courseId}")
    int deletePhysicallyByCourseId(@Param("courseId") Long courseId);

}
