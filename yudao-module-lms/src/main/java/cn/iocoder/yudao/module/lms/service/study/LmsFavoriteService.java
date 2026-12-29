package cn.iocoder.yudao.module.lms.service.study;

import java.util.Set;

/**
 * LMS 课程收藏 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsFavoriteService {

    /**
     * 收藏或取消收藏课程
     *
     * @param userId   用户编号
     * @param courseId 课程编号
     * @return 操作后是否已收藏
     */
    Boolean toggleFavorite(Long userId, Long courseId);

    /**
     * 删除课程的全部收藏
     *
     * @param courseId 课程编号
     */
    void deleteFavoriteByCourseId(Long courseId);

    /**
     * 查询用户收藏的课程编号
     *
     * @param userId 用户编号
     * @return 课程编号
     */
    Set<Long> getFavoriteCourseIds(Long userId);

}
