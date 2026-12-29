package cn.iocoder.yudao.module.lms.dal.mysql.course;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 课程章节 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCourseChapterMapper extends BaseMapperX<LmsCourseChapterDO> {

    default List<LmsCourseChapterDO> selectListByCourseId(Long courseId) {
        return selectList(new LambdaQueryWrapperX<LmsCourseChapterDO>()
                .eq(LmsCourseChapterDO::getCourseId, courseId)
                .orderByAsc(LmsCourseChapterDO::getSort)
                .orderByAsc(LmsCourseChapterDO::getId));
    }

    default Integer selectMaxSortByCourseId(Long courseId) {
        LmsCourseChapterDO chapter = selectFirstOne(new LambdaQueryWrapperX<LmsCourseChapterDO>()
                .eq(LmsCourseChapterDO::getCourseId, courseId)
                .orderByDesc(LmsCourseChapterDO::getSort));
        return chapter == null ? null : chapter.getSort();
    }

    default int deleteListByCourseId(Long courseId) {
        return delete(LmsCourseChapterDO::getCourseId, courseId);
    }

}
