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
        int sort = getNextLessonSort(createReqVO.getChapterId());
        LmsCourseLessonDO lesson = buildLesson(createReqVO).setSort(sort);
        lessonMapper.insert(lesson);
        // 2.2 已发布时增加课时数，并在提交后分批刷新学习中的选课进度；草稿课时学员不可见，不计入课时数
        if (Boolean.TRUE.equals(lesson.getPublished())) {
            courseService.updateCourseLessonCountIncr(createReqVO.getCourseId(), 1);
            JdbcUtils.executeAfterCommit(() -> enrollmentService.refreshEnrollmentListProgressByCourseId(createReqVO.getCourseId()));
        }
        // 2.3 已发布的音视频课时计入课程总时长
        courseService.updateCourseTotalDurationIncr(createReqVO.getCourseId(), getPublishedMediaDuration(lesson));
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
    @Transactional(rollbackFor = Exception.class)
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
        // 1.3 已有学习记录时，不允许修改作业完课方式；避免已提交学员的完课口径不一致
        LmsCourseLessonDO updateObj = buildLesson(updateReqVO);
        if (ObjUtil.notEqual(Boolean.TRUE.equals(lesson.getCompleteOnSubmit()), Boolean.TRUE.equals(updateObj.getCompleteOnSubmit()))
                && learnService.getLessonRecordCountByLessonId(lesson.getId()) > 0) {
            throw exception(LESSON_HAS_RECORD_CANNOT_CHANGE_COMPLETE_POLICY);
        }

        // 2. 更新课时，换章节时排到新章节最后
        if (ObjUtil.notEqual(lesson.getChapterId(), updateReqVO.getChapterId())) {
            int sort = getNextLessonSort(updateReqVO.getChapterId());
            updateObj.setSort(sort);
        }
        lessonMapper.updateById(updateObj);

        // 3. 发布状态变化时，同步课时数，并在提交后分批刷新学习中的选课进度
        boolean oldPublished = Boolean.TRUE.equals(lesson.getPublished());
        boolean newPublished = Boolean.TRUE.equals(updateObj.getPublished());
        if (!oldPublished && newPublished) {
            courseService.updateCourseLessonCountIncr(lesson.getCourseId(), 1);
            // 新发布的课时计入分母，学习中的选课进度随之下降
            JdbcUtils.executeAfterCommit(() -> enrollmentService.refreshEnrollmentListProgressByCourseId(lesson.getCourseId()));
        } else if (oldPublished && !newPublished) {
            courseService.updateCourseLessonCountDecr(lesson.getCourseId(), 1);
            // 提交后分批刷新学习中的选课进度；避免学员已学完其余课时，却因转为草稿的课时一直停留在学习中
            JdbcUtils.executeAfterCommit(() -> enrollmentService.refreshEnrollmentListProgressByCourseId(lesson.getCourseId()));
        }
        // 4. 同步课程总时长；类型、时长、发布状态的变化都体现在已发布音视频时长的差值上
        int durationDiff = getPublishedMediaDuration(updateObj) - getPublishedMediaDuration(lesson);
        if (durationDiff > 0) {
            courseService.updateCourseTotalDurationIncr(lesson.getCourseId(), durationDiff);
        } else if (durationDiff < 0) {
            courseService.updateCourseTotalDurationDecr(lesson.getCourseId(), -durationDiff);
        }
    }

    /**
     * 获得课时计入课程总时长的时长：仅已发布的音视频课时计入
     *
     * @param lesson 课时
     * @return 时长，单位：秒
     */
    private static int getPublishedMediaDuration(LmsCourseLessonDO lesson) {
        return Boolean.TRUE.equals(lesson.getPublished()) && LmsLessonTypeEnum.isMedia(lesson.getType())
                ? ObjUtil.defaultIfNull(lesson.getDuration(), 0) : 0;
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
     * @param chapterId 章节编号
     * @return 显示顺序
     */
    private int getNextLessonSort(Long chapterId) {
        Integer maxSort = lessonMapper.selectMaxSortByChapterId(chapterId);
        return maxSort == null ? 0 : maxSort + 1;
    }

    /**
     * 构建课时，按类型只保留有效字段，避免切换类型后残留旧内容；作业课时不支持试看，也没有时长；仅作业课时可提交即完课
     *
     * @param reqVO 课时信息
     * @return 课时
     */
    private LmsCourseLessonDO buildLesson(LmsCourseLessonSaveReqVO reqVO) {
        boolean file = LmsLessonTypeEnum.isFile(reqVO.getType());
        boolean link = LmsLessonTypeEnum.LINK.getType().equals(reqVO.getType());
        boolean homework = LmsLessonTypeEnum.HOMEWORK.getType().equals(reqVO.getType());
        return BeanUtils.toBean(reqVO, LmsCourseLessonDO.class, lesson -> lesson
                .setUrl(file || link ? reqVO.getUrl() : "")
                .setContent(file || link ? "" : reqVO.getContent())
                .setDuration(homework ? 0 : ObjUtil.defaultIfNull(reqVO.getDuration(), 0))
                .setInstructorNotes(StrUtil.nullToEmpty(reqVO.getInstructorNotes()))
                .setPublished(ObjUtil.defaultIfNull(reqVO.getPublished(), Boolean.TRUE))
                .setPreview(reqVO.getPreview() == null || homework ? Boolean.FALSE : reqVO.getPreview())
                .setCompleteOnSubmit(homework ? ObjUtil.defaultIfNull(reqVO.getCompleteOnSubmit(), Boolean.FALSE) : Boolean.FALSE));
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
        int deleteCount = lessonMapper.deleteById(id);
        if (deleteCount == 0) {
            throw exception(LESSON_NOT_EXISTS);
        }
        // 2.2 已发布时减少课时数，并在提交后分批刷新学习中的选课进度；避免学员已学完其余课时，却因删除的课时一直停留在学习中
        // 草稿课时未计入课时数，也不影响选课进度，无需处理
        if (Boolean.TRUE.equals(lesson.getPublished())) {
            courseService.updateCourseLessonCountDecr(lesson.getCourseId(), 1);
            JdbcUtils.executeAfterCommit(() -> enrollmentService.refreshEnrollmentListProgressByCourseId(lesson.getCourseId()));
        }
        // 2.3 已发布的音视频课时从课程总时长中扣除
        courseService.updateCourseTotalDurationDecr(lesson.getCourseId(), getPublishedMediaDuration(lesson));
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
    public LmsCourseLessonDO validatePreviewLesson(Long courseId, Long lessonId) {
        // 1. 校验课时属于该课程，且已发布
        LmsCourseLessonDO lesson = getLesson(lessonId);
        boolean visible = lesson != null && ObjUtil.equal(lesson.getCourseId(), courseId)
                && Boolean.TRUE.equals(lesson.getPublished());
        if (!visible) {
            throw exception(LESSON_NOT_EXISTS);
        }
        // 2. 校验课时已开启试看，且不是作业课时
        boolean previewable = Boolean.TRUE.equals(lesson.getPreview())
                && ObjUtil.notEqual(lesson.getType(), LmsLessonTypeEnum.HOMEWORK.getType());
        if (!previewable) {
            throw exception(LESSON_NOT_PREVIEWABLE);
        }
        return lesson;
    }

    @Override
    public List<LmsCourseLessonDO> getLessonListByCourseId(Long courseId) {
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(courseId);
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(courseId);
        Map<Long, List<LmsCourseLessonDO>> lessonMap = convertMultiMap(lessons, LmsCourseLessonDO::getChapterId);
        return convertListByFlatMap(chapters, chapter ->
                lessonMap.getOrDefault(chapter.getId(), Collections.emptyList()).stream());
    }

    @Override
    public List<LmsCourseLessonDO> getPublishedLessonListByCourseId(Long courseId) {
        List<LmsCourseLessonDO> lessons = getLessonListByCourseId(courseId);
        return filterList(lessons, lesson -> Boolean.TRUE.equals(lesson.getPublished()));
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

    @Override
    public List<LmsCourseLessonDO> searchPublishedLessonList(Collection<Long> courseIds, String keyword, int limit) {
        if (CollUtil.isEmpty(courseIds)) {
            return Collections.emptyList();
        }
        return lessonMapper.selectSearchPublishedListByCourseIds(courseIds, keyword, limit);
    }

}
