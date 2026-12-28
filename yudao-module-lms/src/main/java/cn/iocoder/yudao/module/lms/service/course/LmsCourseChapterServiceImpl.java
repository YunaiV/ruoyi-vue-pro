package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseOutlineSortReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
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
    @Transactional(rollbackFor = Exception.class)
    public Long createChapter(LmsCourseChapterSaveReqVO createReqVO) {
        // 1. 锁定课程
        courseService.validateCourseExistsForUpdate(createReqVO.getCourseId());

        // 2. 插入章节
        LmsCourseChapterDO last = CollUtil.getLast(chapterMapper.selectListByCourseId(createReqVO.getCourseId()));
        LmsCourseChapterDO chapter = BeanUtils.toBean(createReqVO, LmsCourseChapterDO.class)
                .setSort(last == null ? 0 : last.getSort() + 1);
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
        chapterMapper.updateById(new LmsCourseChapterDO().setId(updateReqVO.getId())
                .setName(updateReqVO.getName()).setDescription(updateReqVO.getDescription()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOutlineSort(LmsCourseOutlineSortReqVO sortReqVO) {
        // 1.1 锁定课程
        courseService.validateCourseExistsForUpdate(sortReqVO.getCourseId());
        // 1.2 校验章节、课时与数据库一致，避免覆盖他人刚新增或删除的内容
        List<LmsCourseChapterDO> dbChapters = chapterMapper.selectListByCourseId(sortReqVO.getCourseId());
        List<LmsCourseLessonDO> dbLessons = courseLessonService.getLessonList(sortReqVO.getCourseId());
        Set<Long> dbChapterIds = convertSet(dbChapters, LmsCourseChapterDO::getId);
        Set<Long> dbLessonIds = convertSet(dbLessons, LmsCourseLessonDO::getId);
        List<Long> chapterIds = convertList(sortReqVO.getChapters(), LmsCourseOutlineSortReqVO.Chapter::getId);
        // TODO @AI：“CollUtil.emptyIfNull(”看看能不能去掉。agents md 里加下，非必要不要使用类似 CollUtil.emptyIfNull(保持代码的简洁；
        List<Long> lessonIds = convertListByFlatMap(sortReqVO.getChapters(), chapter ->
                CollUtil.emptyIfNull(chapter.getLessonIds()).stream());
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
            List<Long> ids = CollUtil.emptyIfNull(chapter.getLessonIds());
            for (int j = 0; j < ids.size(); j++) {
                updateLessons.add(new LmsCourseLessonDO().setId(ids.get(j)).setChapterId(chapter.getId()).setSort(j));
            }
        }
        chapterMapper.updateBatch(updateChapters);
        courseLessonService.updateLessonList(updateLessons);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定课程后，按最新的课时校验
    public void deleteChapter(Long id) {
        // 1.1 校验存在
        LmsCourseChapterDO chapter = chapterMapper.selectById(id);
        if (chapter == null) {
            throw exception(CHAPTER_NOT_EXISTS);
        }
        // 1.2 锁定课程后，校验章节下没有课时
        courseService.validateCourseExistsForUpdate(chapter.getCourseId());
        if (courseLessonService.getLessonCountByChapterId(id) > 0) {
            throw exception(CHAPTER_HAS_LESSON);
        }

        // 2. 删除章节
        chapterMapper.deleteById(id);
    }

    @Override
    public void deleteChapterByCourseId(Long courseId) {
        chapterMapper.deleteByCourseId(courseId);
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
    public List<LmsCourseChapterDO> getChapterList(Long courseId) {
        return chapterMapper.selectListByCourseId(courseId);
    }

}
