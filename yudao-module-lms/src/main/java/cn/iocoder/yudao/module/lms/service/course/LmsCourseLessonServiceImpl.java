package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertListByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getMaxValue;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程课时 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCourseLessonServiceImpl implements LmsCourseLessonService {

    @Resource
    private LmsCourseLessonMapper lessonMapper;

    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsLearnService learnService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsEnrollmentService enrollmentService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createLesson(LmsCourseLessonSaveReqVO createReqVO) {
        // 1. 校验课程与章节存在
        courseService.validateCourseExists(createReqVO.getCourseId());
        courseChapterService.validateChapterExists(createReqVO.getChapterId(), createReqVO.getCourseId());

        // 2.1 插入课时
        LmsCourseLessonDO lesson = buildLesson(createReqVO)
                .setSort(getNextLessonSort(createReqVO.getCourseId(), createReqVO.getChapterId()));
        lessonMapper.insert(lesson);
        // 2.2 增加课时数
        courseService.increaseCourseLessonCount(createReqVO.getCourseId(), 1);
        return lesson.getId();
    }

    @Override
    public void createLessonList(List<LmsCourseLessonDO> lessons) {
        if (CollUtil.isEmpty(lessons)) {
            return;
        }
        lessonMapper.insertBatch(lessons);
    }

    @Override
    public void updateLesson(LmsCourseLessonSaveReqVO updateReqVO) {
        // 1.1 校验课程、课时与章节存在
        courseService.validateCourseExists(updateReqVO.getCourseId());
        LmsCourseLessonDO lesson = validateLessonExists(updateReqVO.getId());
        if (ObjUtil.notEqual(lesson.getCourseId(), updateReqVO.getCourseId())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        courseChapterService.validateChapterExists(updateReqVO.getChapterId(), updateReqVO.getCourseId());
        // 1.2 已有学习记录时，不允许修改类型
        if (ObjUtil.notEqual(lesson.getType(), updateReqVO.getType())
                && learnService.getLessonRecordCountByLessonId(lesson.getId()) > 0) {
            throw exception(LESSON_HAS_RECORD_CANNOT_CHANGE_TYPE);
        }

        // 2. 更新课时，换章节时排到新章节最后
        LmsCourseLessonDO updateObj = buildLesson(updateReqVO);
        if (ObjUtil.notEqual(lesson.getChapterId(), updateReqVO.getChapterId())) {
            updateObj.setSort(getNextLessonSort(updateReqVO.getCourseId(), updateReqVO.getChapterId()));
        }
        lessonMapper.updateById(updateObj);
    }

    @Override
    public void updateLessonList(List<LmsCourseLessonDO> lessons) {
        if (CollUtil.isEmpty(lessons)) {
            return;
        }
        lessonMapper.updateBatch(lessons);
    }

    /**
     * 获得章节内下一个课时的显示顺序，章节下没有课时时从 0 开始
     *
     * @param courseId 课程编号
     * @param chapterId 章节编号
     * @return 显示顺序
     */
    private int getNextLessonSort(Long courseId, Long chapterId) {
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(courseId);
        // TODO DONE @AI：CollectionUtils 是不是可以抽个方法噢？我记得有个 max？；已复用 CollectionUtils#getMaxValue
        Integer maxSort = getMaxValue(filterList(lessons, lesson -> chapterId.equals(lesson.getChapterId())),
                LmsCourseLessonDO::getSort);
        return maxSort == null ? 0 : maxSort + 1;
    }

    /**
     * 构建课时，按类型只保留有效字段，避免切换类型后残留旧内容
     *
     * @param reqVO 课时信息
     * @return 课时
     */
    private LmsCourseLessonDO buildLesson(LmsCourseLessonSaveReqVO reqVO) {
        boolean file = LmsLessonTypeEnum.isFile(reqVO.getType());
        boolean link = LmsLessonTypeEnum.LINK.getType().equals(reqVO.getType());
        return BeanUtils.toBean(reqVO, LmsCourseLessonDO.class, lesson -> lesson
                .setUrl(file || link ? reqVO.getUrl() : "")
                .setContent(file || link ? "" : reqVO.getContent())
                .setDuration(LmsLessonTypeEnum.isMedia(reqVO.getType()) ? reqVO.getDuration() : 0)
                .setInstructorNotes(StrUtil.nullToEmpty(reqVO.getInstructorNotes())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteLesson(Long id) {
        // 1.1 校验存在
        LmsCourseLessonDO lesson = validateLessonExists(id);
        // 1.2 校验没有学习记录
        if (learnService.getLessonRecordCountByLessonId(id) > 0) {
            throw exception(LESSON_HAS_RECORD_CANNOT_DELETE);
        }

        // 2.1 删除课时；重复删除时抛出异常，避免重复减少课时数
        if (lessonMapper.deleteById(id) == 0) {
            throw exception(LESSON_NOT_EXISTS);
        }
        // 2.2 减少课时数
        courseService.decreaseCourseLessonCount(lesson.getCourseId(), 1);

        // 3. 提交后分批刷新学习中的选课进度；避免学员已学完其余课时，却因删除的课时一直停留在学习中
        JdbcUtils.executeAfterCommit(() -> enrollmentService.refreshEnrollmentListProgressByCourseId(lesson.getCourseId()));
    }

    @Override
    public void deleteLessonListByCourseId(Long courseId) {
        lessonMapper.deleteListByCourseId(courseId);
    }

    @VisibleForTesting
    LmsCourseLessonDO validateLessonExists(Long id) {
        LmsCourseLessonDO lesson = id == null ? null : lessonMapper.selectById(id);
        if (lesson == null) {
            throw exception(LESSON_NOT_EXISTS);
        }
        return lesson;
    }

    @Override
    public LmsCourseLessonDO getLesson(Long id) {
        return lessonMapper.selectById(id);
    }

    @Override
    public List<LmsCourseLessonDO> getLessonList(Long courseId) {
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterList(courseId);
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(courseId);
        Map<Long, List<LmsCourseLessonDO>> lessonMap = convertMultiMap(lessons, LmsCourseLessonDO::getChapterId);
        return convertListByFlatMap(chapters, chapter ->
                lessonMap.getOrDefault(chapter.getId(), Collections.emptyList()).stream());
    }

    @Override
    public List<LmsCourseLessonDO> getLessonList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return lessonMapper.selectByIds(ids);
    }

    @Override
    public Long getLessonCountByChapterId(Long chapterId) {
        return lessonMapper.selectCountByChapterId(chapterId);
    }

}
