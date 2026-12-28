package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseCopyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.mysql.cert.LmsCertTemplateMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseChapterMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseLessonMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanScheduleMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsEnrollmentMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsFavoriteMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsCourseQaMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.util.LmsAttachmentUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@DataPermission(enable = false) // 删除校验需要统计全部引用的选课，所以忽略数据权限 TODO @AI：case by case 去处理；
public class LmsCourseServiceImpl implements LmsCourseService {

    // TODO @AI：跨模块不要处理 mapper；
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsCourseChapterMapper chapterMapper;
    @Resource
    private LmsCourseLessonMapper lessonMapper;
    @Resource
    private LmsCertTemplateMapper certTemplateMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;
    @Resource
    private LmsPlanScheduleMapper scheduleMapper;
    @Resource
    private LmsEnrollmentMapper enrollmentMapper;
    @Resource
    private LmsCourseQaMapper courseQaMapper;
    @Resource
    private LmsFavoriteMapper favoriteMapper;

    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCourse(LmsCourseSaveReqVO createReqVO) {
        // 1. 校验分类、讲师与证书模板
        categoryService.validateCategoryEnabled(createReqVO.getCategoryId());
        lecturerService.validateLecturerList(createReqVO.getLecturerIds());
        validateCertTemplate(createReqVO.getCertificateTemplateId());

        // 2. 插入课程，讲师按顺序去重
        // TODO @AI：“CollUtil.distinct(”我们应该不做这个，相信前端。agents md 强调下；
        LmsCourseDO course = BeanUtils.toBean(createReqVO, LmsCourseDO.class, item -> item.setId(null)
                .setLecturerIds(CollUtil.distinct(createReqVO.getLecturerIds()))
                // TODO @AI：为什么需要有 buildAttachmentList？
                .setAttachments(LmsAttachmentUtils.buildAttachmentList(createReqVO.getAttachments()))
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setLessonCount(0));
        courseMapper.insert(course);
        return course.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCourse(LmsCourseSaveReqVO updateReqVO) {
        // 1.1 校验存在
        LmsCourseDO course = validateCourseExists(updateReqVO.getId());
        // 1.2 校验分类，未改分类时允许保留已停用的分类
        // TODO @AI：就是校验。不要区分这个。保持和别的模块一致。agents md 加下；
        if (ObjUtil.notEqual(course.getCategoryId(), updateReqVO.getCategoryId())) {
            categoryService.validateCategoryEnabled(updateReqVO.getCategoryId());
        }
        // 1.3 校验新增的讲师与证书模板
        // TODO @AI：“CollUtil.subtractToList(”、“CollUtil.emptyIfNull(” 是不是去掉噢。agents md 搞下；
        lecturerService.validateLecturerList(CollUtil.subtractToList(
                CollUtil.emptyIfNull(updateReqVO.getLecturerIds()), course.getLecturerIds()));
        validateCertTemplate(updateReqVO.getCertificateTemplateId());

        // 2. 更新课程，讲师按顺序去重；状态与课时数不受影响
        courseMapper.updateById(BeanUtils.toBean(updateReqVO, LmsCourseDO.class, item -> item
                .setLecturerIds(CollUtil.distinct(updateReqVO.getLecturerIds()))
                // TODO @AI：为什么需要有 buildAttachmentList？
                .setAttachments(LmsAttachmentUtils.buildAttachmentList(updateReqVO.getAttachments()))));
    }

    // TODO @AI：是不是抽到 certTemplateMapperservice 里噢。这个也写到 agents md 里噢；
    @VisibleForTesting
    void validateCertTemplate(Long certificateTemplateId) {
        if (certificateTemplateId > 0 && certTemplateMapper.selectById(certificateTemplateId) == null) {
            throw exception(CERT_TEMPLATE_NOT_EXISTS);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCourseStatus(Long id, Integer status) {
        // 1.1 锁定课程，避免发布期间增删课时
        LmsCourseDO course = courseMapper.selectByIdForUpdate(id);
        if (course == null) {
            throw exception(COURSE_NOT_EXISTS);
        }
        // 1.2 校验状态流转
        boolean published = LmsCourseStatusEnum.PUBLISHED.getStatus().equals(course.getStatus());
        LmsCourseDO updateObj = new LmsCourseDO().setStatus(status);
        if (LmsCourseStatusEnum.PUBLISHED.getStatus().equals(status) && !published) {
            validateCourseForPublish(course);
            updateObj.setPublishTime(LocalDateTime.now());
        } else if (!LmsCourseStatusEnum.OFFLINE.getStatus().equals(status) || !published) {
            throw exception(COURSE_STATUS_TRANSITION_INVALID);
        }

        // 2. 更新状态
        if (courseMapper.updateByIdAndStatus(id, course.getStatus(), updateObj) == 0) {
            throw exception(COURSE_STATUS_TRANSITION_INVALID);
        }
    }

    // TODO @AI：注释；
    @VisibleForTesting
    void validateCourseForPublish(LmsCourseDO course) {
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(course.getId());
        if (CollUtil.isEmpty(lessons)) {
            throw exception(COURSE_PUBLISH_NO_LESSON);
        }
        lessons.forEach(lesson -> {
            if (LmsLessonTypeEnum.isMedia(lesson.getType()) && lesson.getDuration() <= 0) {
                throw exception(LESSON_DURATION_REQUIRED, lesson.getName());
            }
        });
        validateCertTemplate(course.getCertificateTemplateId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyCourse(LmsCourseCopyReqVO copyReqVO) {
        // 1. 校验存在
        LmsCourseDO source = validateCourseExists(copyReqVO.getId());
        List<LmsCourseChapterDO> chapters = chapterMapper.selectListByCourseId(source.getId());
        List<LmsCourseLessonDO> lessons = lessonMapper.selectListByCourseId(source.getId());

        // 2.1 复制课程
        // TODO @AI：beanutils；然后不过度；然后清空一些字段，更好维护；120 静态枚举起来；
        LmsCourseDO course = new LmsCourseDO()
                .setName(StrUtil.blankToDefault(copyReqVO.getName(), StrUtil.maxLength(source.getName(), 120) + "（副本）"))
                .setCategoryId(source.getCategoryId()).setLecturerIds(source.getLecturerIds()).setCoverUrl(source.getCoverUrl())
                .setIntroduction(source.getIntroduction()).setDescription(source.getDescription())
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setDisableSelfLearning(source.getDisableSelfLearning())
                .setSequential(source.getSequential()).setAllowDrag(source.getAllowDrag()).setAllowSpeed(source.getAllowSpeed())
                .setCredit(source.getCredit()).setCertificateTemplateId(source.getCertificateTemplateId())
                .setCertificateValidDays(source.getCertificateValidDays()).setLessonCount(lessons.size())
                .setAttachments(source.getAttachments()).setSort(source.getSort());
        courseMapper.insert(course);
        // 2.2 复制章节与课时
        // TODO @AI：为什么不能批量 insert 噢？
        Map<Long, Long> chapterIdMap = new HashMap<>();
        chapters.forEach(chapter -> {
            LmsCourseChapterDO newChapter = new LmsCourseChapterDO().setCourseId(course.getId()).setName(chapter.getName())
                    .setDescription(chapter.getDescription()).setSort(chapter.getSort());
            chapterMapper.insert(newChapter);
            chapterIdMap.put(chapter.getId(), newChapter.getId());
        });
        lessons.forEach(lesson -> lessonMapper.insert(new LmsCourseLessonDO().setCourseId(course.getId())
                .setChapterId(chapterIdMap.get(lesson.getChapterId())).setName(lesson.getName()).setType(lesson.getType())
                .setUrl(lesson.getUrl()).setSubtitleUrl(lesson.getSubtitleUrl())
                .setContent(lesson.getContent()).setDuration(lesson.getDuration())
                .setInstructorNotes(lesson.getInstructorNotes()).setSort(lesson.getSort())));
        return course.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCourse(Long id) {
        // 1.1 校验存在且未发布
        LmsCourseDO course = courseMapper.selectByIdForUpdate(id);
        if (course == null) {
            throw exception(COURSE_NOT_EXISTS);
        }
        if (LmsCourseStatusEnum.PUBLISHED.getStatus().equals(course.getStatus())) {
            throw exception(COURSE_DELETE_PUBLISHED);
        }
        // 1.2 校验没有被使用
        if (planCourseMapper.selectCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_PLAN);
        }
        if (enrollmentMapper.selectCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_ENROLLMENT);
        }
        if (scheduleMapper.selectCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_SCHEDULE);
        }
        if (courseQaMapper.selectCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_QA);
        }

        // 2. 删除课程及其大纲与收藏
        courseMapper.deleteById(id);
        chapterMapper.deleteByCourseId(id);
        lessonMapper.deleteByCourseId(id);
        favoriteMapper.deleteByCourseId(id);
    }

    @Override
    public LmsCourseDO validateCourseExists(Long id) {
        LmsCourseDO course = id == null ? null : courseMapper.selectById(id);
        if (course == null) {
            throw exception(COURSE_NOT_EXISTS);
        }
        return course;
    }

    @Override
    public LmsCourseDO getCourse(Long id) {
        return courseMapper.selectById(id);
    }

    @Override
    public PageResult<LmsCourseDO> getCatalogCoursePage(LmsPortalCoursePageReqVO pageReqVO) {
        Set<Long> categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        if (categoryIds != null && categoryIds.isEmpty()) {
            return PageResult.empty();
        }
        return courseMapper.selectCatalogPage(pageReqVO, categoryIds);
    }

    @Override
    public LmsCourseDO validateCatalogCourse(Long id) {
        LmsCourseDO course = courseMapper.selectById(id);
        if (course == null || ObjUtil.notEqual(course.getStatus(), LmsCourseStatusEnum.PUBLISHED.getStatus())
                || Boolean.TRUE.equals(course.getDisableSelfLearning())) {
            throw exception(PORTAL_COURSE_NOT_OPEN);
        }
        return course;
    }

    @Override
    public PageResult<LmsCourseDO> getCoursePage(LmsCoursePageReqVO pageReqVO) {
        Set<Long> categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        //  TODO @AI：CollUtil isEmpty
        if (categoryIds != null && categoryIds.isEmpty()) {
            return PageResult.empty();
        }
        return courseMapper.selectPage(pageReqVO, categoryIds, pageReqVO.getLecturerId());
    }

    @Override
    public Map<Long, LmsCourseDO> getCourseMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(courseMapper.selectByIds(ids), LmsCourseDO::getId);
    }

    @Override
    public Map<Long, List<LmsLecturerDO>> getLecturerListMap(Collection<Long> courseIds) {
        if (CollUtil.isEmpty(courseIds)) {
            return Collections.emptyMap();
        }
        List<LmsCourseDO> courses = courseMapper.selectByIds(courseIds);
        // TODO @AI：getLecturerMap
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(
                convertSetByFlatMap(courses, course -> course.getLecturerIds().stream()));
        return convertMap(courses, LmsCourseDO::getId, course -> convertList(course.getLecturerIds(), lecturerMap::get));
    }

}
