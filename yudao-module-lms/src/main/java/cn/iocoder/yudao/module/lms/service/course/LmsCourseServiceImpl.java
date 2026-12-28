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
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.cert.LmsCertTemplateService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import cn.iocoder.yudao.module.lms.util.LmsAttachmentUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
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
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCourseServiceImpl implements LmsCourseService {

    /**
     * 复制课程时，原课程名称保留的最大长度，为后缀预留空间
     */
    private static final int COPY_NAME_MAX_LENGTH = 120;
    /**
     * 复制课程时，默认名称的后缀
     */
    private static final String COPY_NAME_SUFFIX = "（副本）";

    // TODO DONE @AI：跨模块不要处理 mapper；已只保留 LmsCourseMapper，其余改为调用对应的 Service
    @Resource
    private LmsCourseMapper courseMapper;

    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsCertTemplateService certTemplateService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseChapterService courseChapterService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseLessonService courseLessonService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanScheduleService planScheduleService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsEnrollmentService enrollmentService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseQaService courseQaService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsFavoriteService favoriteService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCourse(LmsCourseSaveReqVO createReqVO) {
        // 1. 校验分类、讲师与证书模板
        categoryService.validateCategoryEnabled(createReqVO.getCategoryId());
        lecturerService.validateLecturerList(createReqVO.getLecturerIds());
        certTemplateService.validateCertTemplate(createReqVO.getCertificateTemplateId());

        // 2. 插入课程
        // TODO DONE @AI：“CollUtil.distinct(”我们应该不做这个，相信前端。agents md 强调下；已去掉去重，直接使用前端传入的讲师
        LmsCourseDO course = BeanUtils.toBean(createReqVO, LmsCourseDO.class, item -> item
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
        validateCourseExists(updateReqVO.getId());
        // 1.2 校验分类、讲师与证书模板
        // TODO DONE @AI：就是校验。不要区分这个。保持和别的模块一致。agents md 加下；已统一直接校验分类
        categoryService.validateCategoryEnabled(updateReqVO.getCategoryId());
        // TODO DONE @AI：“CollUtil.subtractToList(”、“CollUtil.emptyIfNull(” 是不是去掉噢。agents md 搞下；已去掉，统一校验传入的全部讲师
        lecturerService.validateLecturerList(updateReqVO.getLecturerIds());
        // TODO DONE @AI：是不是抽到 certTemplateMapperservice 里噢。这个也写到 agents md 里噢；已抽到 LmsCertTemplateService#validateCertTemplate
        certTemplateService.validateCertTemplate(updateReqVO.getCertificateTemplateId());

        // 2. 更新课程，状态与课时数不受影响
        courseMapper.updateById(BeanUtils.toBean(updateReqVO, LmsCourseDO.class, item -> item
                // TODO @AI：为什么需要有 buildAttachmentList？
                .setAttachments(LmsAttachmentUtils.buildAttachmentList(updateReqVO.getAttachments()))));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCourseStatus(Long id, Integer status) {
        // 1.1 锁定课程，避免发布期间增删课时
        LmsCourseDO course = validateCourseExistsForUpdate(id);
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

    // TODO DONE @AI：注释；已补充方法注释
    /**
     * 校验课程是否满足发布条件：至少有一个课时，音视频课时已设置时长，证书模板存在
     *
     * @param course 课程
     */
    @VisibleForTesting
    void validateCourseForPublish(LmsCourseDO course) {
        // 1. 校验课时
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(course.getId());
        if (CollUtil.isEmpty(lessons)) {
            throw exception(COURSE_PUBLISH_NO_LESSON);
        }
        lessons.forEach(lesson -> {
            if (LmsLessonTypeEnum.isMedia(lesson.getType()) && lesson.getDuration() <= 0) {
                throw exception(LESSON_DURATION_REQUIRED, lesson.getName());
            }
        });

        // 2. 校验证书模板
        certTemplateService.validateCertTemplate(course.getCertificateTemplateId());
    }

    @Override
    public void updateCourseLessonCount(Long id, Integer lessonCount) {
        courseMapper.updateById(new LmsCourseDO().setId(id).setLessonCount(lessonCount));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyCourse(LmsCourseCopyReqVO copyReqVO) {
        // 1. 校验存在
        LmsCourseDO source = validateCourseExists(copyReqVO.getId());
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterList(source.getId());
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(source.getId());

        // 2. 复制课程
        // TODO DONE @AI：beanutils；然后不过度；然后清空一些字段，更好维护；120 静态枚举起来；已改用 BeanUtils 复制后清空字段，名称长度与后缀抽为常量
        String name = StrUtil.blankToDefault(copyReqVO.getName(),
                StrUtil.maxLength(source.getName(), COPY_NAME_MAX_LENGTH) + COPY_NAME_SUFFIX);
        LmsCourseDO course = BeanUtils.toBean(source, LmsCourseDO.class, item -> item.setId(null)
                .setName(name).setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setPublishTime(null)
                .setLessonCount(lessons.size()).clean());
        courseMapper.insert(course);

        // 3.1 复制章节
        // TODO DONE @AI：为什么不能批量 insert 噢？已改为批量插入，利用回填的编号构建新旧章节的映射
        List<LmsCourseChapterDO> newChapters = BeanUtils.toBean(chapters, LmsCourseChapterDO.class, item ->
                item.setId(null).setCourseId(course.getId()).clean());
        courseChapterService.createChapterList(newChapters);
        // 3.2 复制课时
        Map<Long, Long> chapterIdMap = new HashMap<>(); // key：原章节编号；value：新章节编号
        for (int i = 0; i < chapters.size(); i++) {
            chapterIdMap.put(chapters.get(i).getId(), newChapters.get(i).getId());
        }
        List<LmsCourseLessonDO> newLessons = BeanUtils.toBean(lessons, LmsCourseLessonDO.class, item ->
                item.setId(null).setCourseId(course.getId()).setChapterId(chapterIdMap.get(item.getChapterId())).clean());
        courseLessonService.createLessonList(newLessons);
        return course.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    // TODO DONE @AI：case by case 去处理；已去掉类级别的注解，只在删除课程时忽略数据权限
    @DataPermission(enable = false) // 删除校验需要统计全部引用的选课，所以忽略数据权限
    public void deleteCourse(Long id) {
        // 1.1 校验存在且未发布
        LmsCourseDO course = validateCourseExistsForUpdate(id);
        if (LmsCourseStatusEnum.PUBLISHED.getStatus().equals(course.getStatus())) {
            throw exception(COURSE_DELETE_PUBLISHED);
        }
        // 1.2 校验没有被使用
        if (planService.getPlanCourseCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_PLAN);
        }
        if (enrollmentService.getEnrollmentCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_ENROLLMENT);
        }
        if (planScheduleService.getScheduleCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_SCHEDULE);
        }
        if (courseQaService.getCourseQaCountByCourseId(id) > 0) {
            throw exception(COURSE_USED_BY_QA);
        }

        // 2. 删除课程及其大纲与收藏
        courseMapper.deleteById(id);
        courseChapterService.deleteChapterByCourseId(id);
        courseLessonService.deleteLessonByCourseId(id);
        favoriteService.deleteFavoriteByCourseId(id);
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
    public LmsCourseDO validateCourseExistsForUpdate(Long id) {
        LmsCourseDO course = courseMapper.selectByIdForUpdate(id);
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
        Set<Long> categoryIds = null;
        if (pageReqVO.getCategoryId() != null) {
            categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
            if (CollUtil.isEmpty(categoryIds)) {
                return PageResult.empty();
            }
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
        Set<Long> categoryIds = null;
        if (pageReqVO.getCategoryId() != null) {
            categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
            //  TODO DONE @AI：CollUtil isEmpty；已改用 CollUtil.isEmpty，并且只在传入分类时查询
            if (CollUtil.isEmpty(categoryIds)) {
                return PageResult.empty();
            }
        }
        return courseMapper.selectPage(pageReqVO, categoryIds, pageReqVO.getLecturerId());
    }

    // TODO DONE @AI：getLecturerMap；已删除 getLecturerListMap，由调用方使用 LmsLecturerService#getLecturerMap 组装，避免重复查询课程
    @Override
    public List<LmsCourseDO> getCourseList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return courseMapper.selectByIds(ids);
    }

    @Override
    public List<LmsCourseDO> getCourseListByLecturerIds(Collection<Long> lecturerIds) {
        if (CollUtil.isEmpty(lecturerIds)) {
            return Collections.emptyList();
        }
        return courseMapper.selectListByLecturerIds(lecturerIds);
    }

    @Override
    public Long getCourseCountByCategoryId(Long categoryId) {
        return courseMapper.selectCountByCategoryId(categoryId);
    }

    @Override
    public Long getCourseCountByLecturerId(Long lecturerId) {
        return courseMapper.selectCountByLecturerId(lecturerId);
    }

}
