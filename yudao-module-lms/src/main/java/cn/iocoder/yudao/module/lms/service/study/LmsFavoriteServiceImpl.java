package cn.iocoder.yudao.module.lms.service.study;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsFavoriteMapper;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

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

    // TODO @AI：创建收藏，取消收藏，要调整成 2 个接口。agents md 记录下；
    @Override
    public Boolean toggleFavorite(Long userId, Long courseId) {
        // 1. 已收藏时，取消收藏；并发收藏可能产生重复行，一并删除
        if (favoriteMapper.deleteByUserIdAndCourseId(userId, courseId) > 0) {
            return false;
        }

        // 2. 未收藏时，新增收藏
        courseService.validateCourseExists(courseId);
        favoriteMapper.insert(new LmsFavoriteDO().setUserId(userId).setCourseId(courseId));
        return true;
    }

    @Override
    public void deleteFavoriteByCourseId(Long courseId) {
        favoriteMapper.deleteByCourseId(courseId);
    }

    @Override
    public Set<Long> getFavoriteCourseIds(Long userId) {
        return convertSet(favoriteMapper.selectListByUserId(userId), LmsFavoriteDO::getCourseId);
    }

}
