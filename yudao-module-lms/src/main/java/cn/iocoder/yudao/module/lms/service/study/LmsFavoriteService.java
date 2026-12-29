package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;

import java.util.Set;

/**
 * LMS 课程收藏 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsFavoriteService {

    /**
     * 收藏课程；已收藏时直接返回，不重复创建
     *
     * @param courseId 课程编号
     * @param userId   用户编号
     * @return 收藏编号
     */
    Long createFavorite(Long courseId, Long userId);

    /**
     * 取消收藏课程；未收藏时不处理
     *
     * @param courseId 课程编号
     * @param userId   用户编号
     */
    void deleteFavorite(Long courseId, Long userId);

    /**
     * 删除课程的全部收藏
     *
     * @param courseId 课程编号
     */
    void deleteFavoriteListByCourseId(Long courseId);

    /**
     * 查询用户收藏的课程编号
     *
     * @param userId 用户编号
     * @return 课程编号
     */
    Set<Long> getFavoriteCourseIds(Long userId);

    /**
     * 查询用户的课程收藏分页，按收藏时间倒序
     *
     * @param pageParam 分页参数
     * @param userId    用户编号
     * @return 课程收藏分页
     */
    PageResult<LmsFavoriteDO> getFavoritePage(PageParam pageParam, Long userId);

}
