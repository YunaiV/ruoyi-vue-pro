package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseOutlineSortReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertListByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程章节 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCourseChapterServiceImpl implements LmsCourseChapterService {

    @Resource
    private LmsCourseChapterMapper chapterMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseLessonService courseLessonService;

    @Override
    public Long createChapter(LmsCourseChapterSaveReqVO createReqVO) {
        // 1. 校验课程存在
        courseService.validateCourseExists(createReqVO.getCourseId());

        // 2. 插入章节，排在最后
        Integer maxSort = chapterMapper.selectMaxSortByCourseId(createReqVO.getCourseId());
        LmsCourseChapterDO chapter = BeanUtils.toBean(createReqVO, LmsCourseChapterDO.class)
                .setSort(maxSort == null ? 0 : maxSort + 1);
        chapterMapper.insert(chapter);
        return chapter.getId();
    }

    @Override
    public void createChapterList(List<LmsCourseChapterDO> chapters) {
        if (CollUtil.isEmpty(chapters)) {
            return;
        }
        chapterMapper.insertBatch(chapters);
    }

    @Override
    public void updateChapter(LmsCourseChapterSaveReqVO updateReqVO) {
        // 1. 校验存在且属于该课程
        validateChapterExists(updateReqVO.getId(), updateReqVO.getCourseId());

        // 2. 更新章节
        LmsCourseChapterDO updateObj = new LmsCourseChapterDO().setId(updateReqVO.getId())
                .setName(updateReqVO.getName()).setDescription(updateReqVO.getDescription());
        chapterMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOutlineSort(LmsCourseOutlineSortReqVO sortReqVO) {
        // 1.1 校验课程存在
        courseService.validateCourseExists(sortReqVO.getCourseId());
        // 1.2 校验章节、课时与数据库一致，避免覆盖他人刚新增或删除的内容
        List<LmsCourseChapterDO> dbChapters = chapterMapper.selectListByCourseId(sortReqVO.getCourseId());
        List<LmsCourseLessonDO> dbLessons = courseLessonService.getLessonListByCourseId(sortReqVO.getCourseId());
        Set<Long> dbChapterIds = convertSet(dbChapters, LmsCourseChapterDO::getId);
        Set<Long> dbLessonIds = convertSet(dbLessons, LmsCourseLessonDO::getId);
        List<Long> chapterIds = convertList(sortReqVO.getChapters(), LmsCourseOutlineSortReqVO.Chapter::getId);
        List<Long> lessonIds = convertListByFlatMap(sortReqVO.getChapters(), chapter -> chapter.getLessonIds().stream());
        if (chapterIds.size() != dbChapterIds.size() || !dbChapterIds.containsAll(chapterIds)
                || new HashSet<>(chapterIds).size() != chapterIds.size()
                || lessonIds.size() != dbLessonIds.size() || !dbLessonIds.containsAll(lessonIds)
                || new HashSet<>(lessonIds).size() != lessonIds.size()) {
            throw exception(COURSE_OUTLINE_CHANGED);
        }

        // 2. 更新排序
        List<LmsCourseChapterDO> updateChapters = new ArrayList<>();
        List<LmsCourseLessonDO> updateLessons = new ArrayList<>();
        for (int i = 0; i < sortReqVO.getChapters().size(); i++) {
            LmsCourseOutlineSortReqVO.Chapter chapter = sortReqVO.getChapters().get(i);
            updateChapters.add(new LmsCourseChapterDO().setId(chapter.getId()).setSort(i));
            for (int j = 0; j < chapter.getLessonIds().size(); j++) {
                updateLessons.add(new LmsCourseLessonDO().setId(chapter.getLessonIds().get(j))
                        .setChapterId(chapter.getId()).setSort(j));
            }
        }
        chapterMapper.updateBatch(updateChapters);
        courseLessonService.updateLessonList(updateLessons);
    }

    @Override
    public void deleteChapter(Long id) {
        // 1.1 校验存在
        validateChapterExists(id);
        // 1.2 校验章节下没有课时
        validateChapterHasNoLesson(id);

        // 2. 删除章节
        chapterMapper.deleteById(id);
    }

    @VisibleForTesting
    LmsCourseChapterDO validateChapterExists(Long id) {
        LmsCourseChapterDO chapter = chapterMapper.selectById(id);
        if (chapter == null) {
            throw exception(CHAPTER_NOT_EXISTS);
        }
        return chapter;
    }

    @VisibleForTesting
    void validateChapterHasNoLesson(Long id) {
        if (courseLessonService.getLessonCountByChapterId(id) > 0) {
            throw exception(CHAPTER_HAS_LESSON);
        }
    }

    @Override
    public void deleteChapterListByCourseId(Long courseId) {
        chapterMapper.deleteListByCourseId(courseId);
    }

    @Override
    public void validateChapterExists(Long id, Long courseId) {
        LmsCourseChapterDO chapter = id == null ? null : chapterMapper.selectById(id);
        if (chapter == null) {
            throw exception(CHAPTER_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(chapter.getCourseId(), courseId)) {
            throw exception(CHAPTER_COURSE_MISMATCH);
        }
    }

    @Override
    public LmsCourseChapterDO getChapter(Long id) {
        return chapterMapper.selectById(id);
    }

    @Override
    public List<LmsCourseChapterDO> getChapterListByCourseId(Long courseId) {
        return chapterMapper.selectListByCourseId(courseId);
    }

    @Override
    public List<LmsCourseChapterDO> getChapterList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return chapterMapper.selectByIds(ids);
    }

}
