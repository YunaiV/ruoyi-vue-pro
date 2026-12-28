package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * LMS 课程课时 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCourseLessonService {

    /**
     * 新增课时，排在章节最后，并重算课程的课时数
     *
     * @param createReqVO 新增信息
     * @return 课时编号
     */
    Long createLesson(LmsCourseLessonSaveReqVO createReqVO);

    /**
     * 批量新增课时，用于复制课程，不重算课程的课时数
     *
     * @param lessons 课时列表，新增后会回填编号
     */
    void createLessonList(List<LmsCourseLessonDO> lessons);

    /**
     * 修改课时；已有学习记录时不允许修改类型
     *
     * @param updateReqVO 修改信息
     */
    void updateLesson(LmsCourseLessonSaveReqVO updateReqVO);

    /**
     * 批量更新课时，用于保存大纲排序
     *
     * @param lessons 课时列表，只更新非空字段
     */
    void updateLessonList(List<LmsCourseLessonDO> lessons);

    /**
     * 删除课时；已有学习记录时不允许删除
     *
     * @param id 课时编号
     */
    void deleteLesson(Long id);

    /**
     * 删除课程的全部课时
     *
     * @param courseId 课程编号
     */
    void deleteLessonByCourseId(Long courseId);

    /**
     * 查询课时
     *
     * @param id 课时编号
     * @return 课时
     */
    LmsCourseLessonDO getLesson(Long id);

    /**
     * 查询课程的课时列表
     *
     * @param courseId 课程编号
     * @return 课时列表，按章节顺序、章内顺序排列
     */
    List<LmsCourseLessonDO> getLessonList(Long courseId);

    /**
     * 查询课程的课时列表 Map
     *
     * @param courseId 课程编号
     * @return 课时列表 Map，KEY 为章节编号，课时按章内顺序排列
     */
    default Map<Long, List<LmsCourseLessonDO>> getLessonListMapByCourseId(Long courseId) {
        List<LmsCourseLessonDO> lessons = getLessonList(courseId);
        return convertMultiMap(lessons, LmsCourseLessonDO::getChapterId);
    }

    /**
     * 查询课时列表
     *
     * @param ids 课时编号列表
     * @return 课时列表
     */
    List<LmsCourseLessonDO> getLessonList(Collection<Long> ids);

    /**
     * 查询课时 Map
     *
     * @param ids 课时编号列表
     * @return 课时 Map，KEY 为课时编号
     */
    default Map<Long, LmsCourseLessonDO> getLessonMap(Collection<Long> ids) {
        List<LmsCourseLessonDO> lessons = getLessonList(ids);
        return convertMap(lessons, LmsCourseLessonDO::getId);
    }

    /**
     * 查询课程的课时数量
     *
     * @param courseId 课程编号
     * @return 课时数量
     */
    Long getLessonCountByCourseId(Long courseId);

    /**
     * 查询章节的课时数量
     *
     * @param chapterId 章节编号
     * @return 课时数量
     */
    Long getLessonCountByChapterId(Long chapterId);

}
