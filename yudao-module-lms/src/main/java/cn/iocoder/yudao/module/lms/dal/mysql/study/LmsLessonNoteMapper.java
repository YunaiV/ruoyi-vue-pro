package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonNoteDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * LMS 课时学习笔记 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsLessonNoteMapper extends BaseMapperX<LmsLessonNoteDO> {

    default List<LmsLessonNoteDO> selectListByUserIdAndCourseId(Long userId, Long courseId, Long lessonId) {
        return selectList(new LambdaQueryWrapperX<LmsLessonNoteDO>()
                .eq(LmsLessonNoteDO::getUserId, userId)
                .eq(LmsLessonNoteDO::getCourseId, courseId)
                .eqIfPresent(LmsLessonNoteDO::getLessonId, lessonId)
                .orderByDesc(LmsLessonNoteDO::getId));
    }

}
