package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsFavoriteMapper;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * LMS 课程收藏 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsFavoriteServiceImpl implements LmsFavoriteService {

    @Resource
    private LmsFavoriteMapper favoriteMapper;

    @Resource
    private LmsCourseService courseService;

    @Override
    public Long createFavorite(Long courseId, Long userId) {
        // 1.1 校验课程存在
        courseService.validateCourseExists(courseId);
        // 1.2 已收藏时，直接返回
        LmsFavoriteDO favorite = favoriteMapper.selectByUserIdAndCourseId(userId, courseId);
        if (favorite != null) {
            return favorite.getId();
        }

        // 2. 插入收藏
        favorite = new LmsFavoriteDO().setUserId(userId).setCourseId(courseId);
        favoriteMapper.insert(favorite);
        return favorite.getId();
    }

    @Override
    public void deleteFavorite(Long courseId, Long userId) {
        favoriteMapper.deleteListByUserIdAndCourseId(userId, courseId);
    }

    @Override
    public void deleteFavoriteListByCourseId(Long courseId) {
        favoriteMapper.deleteListByCourseId(courseId);
    }

    @Override
    public Set<Long> getFavoriteCourseIds(Long userId) {
        List<LmsFavoriteDO> favorites = favoriteMapper.selectListByUserId(userId);
        return convertSet(favorites, LmsFavoriteDO::getCourseId);
    }

    @Override
    public PageResult<LmsFavoriteDO> getFavoritePage(PageParam pageParam, Long userId) {
        return favoriteMapper.selectPageByUserId(pageParam, userId);
    }

}
