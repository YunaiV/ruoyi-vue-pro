package cn.iocoder.yudao.module.lms.dal.mysql.course;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 课程课时 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCourseLessonMapper extends BaseMapperX<LmsCourseLessonDO> {

    default List<LmsCourseLessonDO> selectListByCourseId(Long courseId) {
        return selectList(new LambdaQueryWrapperX<LmsCourseLessonDO>()
                .eq(LmsCourseLessonDO::getCourseId, courseId)
                .orderByAsc(LmsCourseLessonDO::getSort)
                .orderByAsc(LmsCourseLessonDO::getId));
    }

    default Integer selectMaxSortByChapterId(Long chapterId) {
        LmsCourseLessonDO lesson = selectFirstOne(new LambdaQueryWrapperX<LmsCourseLessonDO>()
                .eq(LmsCourseLessonDO::getChapterId, chapterId)
                .orderByDesc(LmsCourseLessonDO::getSort));
        return lesson == null ? null : lesson.getSort();
    }

    default Long selectCountByChapterId(Long chapterId) {
        return selectCount(LmsCourseLessonDO::getChapterId, chapterId);
    }

    default int deleteListByCourseId(Long courseId) {
        return delete(LmsCourseLessonDO::getCourseId, courseId);
    }

    default List<LmsCourseLessonDO> selectSearchPublishedListByCourseIds(Collection<Long> courseIds, String keyword, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<LmsCourseLessonDO>()
                .in(LmsCourseLessonDO::getCourseId, courseIds)
                .eq(LmsCourseLessonDO::getPublished, true)
                .and(w -> w.like(LmsCourseLessonDO::getName, keyword)
                        .or().like(LmsCourseLessonDO::getContent, keyword))
                .orderByDesc(LmsCourseLessonDO::getId), limit);
    }

}
