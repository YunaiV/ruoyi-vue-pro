package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.getSumValue;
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
     * 复制课程时，新课程名称的后缀
     */
    private static final String COPY_NAME_SUFFIX = "（副本）";

    @Resource
    private LmsCourseMapper courseMapper;

    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsCertificateTemplateService certificateTemplateService;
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

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    public Long createCourse(LmsCourseSaveReqVO createReqVO) {
        // 1. 校验分类、讲师、可见部门与证书模板
        validateCourseRelations(createReqVO);

        // 2. 插入课程
        LmsCourseDO course = buildCourse(createReqVO)
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setLessonCount(0)
                .setTotalDuration(0).setStudentCount(0);
        courseMapper.insert(course);
        return course.getId();
    }

    @Override
    public void updateCourse(LmsCourseSaveReqVO updateReqVO) {
        // 1.1 校验存在
        LmsCourseDO course = validateCourseExists(updateReqVO.getId());
        // 1.2 校验分类、讲师、可见部门与证书模板
        validateCourseRelations(updateReqVO);

        // 2.1 构建课程，状态与统计数不受影响
        LmsCourseDO updateObj = buildCourse(updateReqVO);
        // 2.2 已发布、非预告课程未填上架时间时，视为立即上架：原上架时间已生效则保留，否则取当前时间
        if (LmsCourseStatusEnum.PUBLISHED.getStatus().equals(course.getStatus())
                && updateObj.getPublishTime() == null && !updateObj.getUpcoming()) {
            LocalDateTime now = LocalDateTime.now();
            boolean effective = course.getPublishTime() != null && !course.getPublishTime().isAfter(now);
            updateObj.setPublishTime(effective ? course.getPublishTime() : now);
        }
        // 2.3 更新课程；上架时间为空时显式置空
        courseMapper.updateForSave(updateObj);
    }

    /**
     * 校验课程关联的分类、讲师、可见部门与证书模板
     *
     * @param reqVO 课程信息
     */
    @VisibleForTesting
    void validateCourseRelations(LmsCourseSaveReqVO reqVO) {
        categoryService.validateCategoryList(reqVO.getCategoryIds());
        lecturerService.validateLecturerList(reqVO.getLecturerIds());
        if (CollUtil.isNotEmpty(reqVO.getDeptIds())) {
            deptApi.validateDeptList(reqVO.getDeptIds());
        }
        certificateTemplateService.validateCertificateTemplate(reqVO.getCertificateTemplateId());
    }

    /**
     * 构建课程；选填字段没有填写时使用空值，保证更新时可以清空
     *
     * @param reqVO 课程信息
     * @return 课程
     */
    private LmsCourseDO buildCourse(LmsCourseSaveReqVO reqVO) {
        List<LmsCourseDO.Attachment> attachments = BeanUtils.toBean(reqVO.getAttachments(), LmsCourseDO.Attachment.class);
        return BeanUtils.toBean(reqVO, LmsCourseDO.class, course -> course
                .setCategoryIds(CollUtil.distinct(CollUtil.emptyIfNull(reqVO.getCategoryIds())))
                .setCoverUrl(StrUtil.nullToEmpty(reqVO.getCoverUrl()))
                .setIntroduction(StrUtil.nullToEmpty(reqVO.getIntroduction()))
                .setDescription(StrUtil.nullToEmpty(reqVO.getDescription()))
                .setLecturerIds(CollUtil.emptyIfNull(reqVO.getLecturerIds()))
                .setDeptIds(CollUtil.distinct(CollUtil.emptyIfNull(reqVO.getDeptIds())))
                .setUpcoming(ObjUtil.defaultIfNull(reqVO.getUpcoming(), Boolean.FALSE))
                .setRequireAcknowledgement(ObjUtil.defaultIfNull(reqVO.getRequireAcknowledgement(), Boolean.FALSE))
                .setAcknowledgementText(StrUtil.nullToEmpty(reqVO.getAcknowledgementText()))
                .setRequireSignOff(ObjUtil.defaultIfNull(reqVO.getRequireSignOff(), Boolean.FALSE))
                .setAttachments(CollUtil.emptyIfNull(attachments)));
    }

    @Override
    public void updateCourseStatus(Long id, Integer status) {
        // 1.1 校验存在
        LmsCourseDO course = validateCourseExists(id);
        // 1.2 校验状态流转
        boolean published = LmsCourseStatusEnum.PUBLISHED.getStatus().equals(course.getStatus());
        LmsCourseDO updateObj = new LmsCourseDO().setStatus(status);
        if (LmsCourseStatusEnum.PUBLISHED.getStatus().equals(status) && !published) {
            validateCourseForPublish(course);
            // 上架时间在未来时保留，即定时上架；预告课程保留原上架时间（可为空）；否则立即上架
            LocalDateTime now = LocalDateTime.now();
            boolean scheduledOrUpcoming = (course.getPublishTime() != null && course.getPublishTime().isAfter(now))
                    || Boolean.TRUE.equals(course.getUpcoming());
            if (!scheduledOrUpcoming) {
                updateObj.setPublishTime(now);
            }
        } else if (!LmsCourseStatusEnum.OFFLINE.getStatus().equals(status) || !published) {
            throw exception(COURSE_STATUS_TRANSITION_INVALID);
        }

        // 2. 更新状态；按原状态更新，避免并发重复操作
        int updateCount = courseMapper.updateByIdAndStatus(id, course.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(COURSE_STATUS_TRANSITION_INVALID);
        }
    }

    /**
     * 校验课程是否满足发布条件：至少有一个已发布课时，已发布的音视频课时已设置时长，证书模板存在
     *
     * @param course 课程
     */
    @VisibleForTesting
    void validateCourseForPublish(LmsCourseDO course) {
        // 1. 校验已发布课时；草稿课时学员不可见，不参与校验
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(course.getId());
        if (CollUtil.isEmpty(lessons)) {
            throw exception(COURSE_PUBLISH_NO_LESSON);
        }
        lessons.forEach(lesson -> {
            if (LmsLessonTypeEnum.isMedia(lesson.getType()) && lesson.getDuration() <= 0) {
                throw exception(LESSON_DURATION_REQUIRED, lesson.getName());
            }
        });

        // 2. 校验证书模板
        certificateTemplateService.validateCertificateTemplate(course.getCertificateTemplateId());
    }

    @Override
    public void updateCourseLessonCountIncr(Long id, int count) {
        courseMapper.updateLessonCountIncr(id, count);
    }

    @Override
    public void updateCourseLessonCountDecr(Long id, int count) {
        courseMapper.updateLessonCountDecr(id, count);
    }

    @Override
    public void updateCourseTotalDurationIncr(Long id, int duration) {
        if (duration <= 0) {
            return;
        }
        courseMapper.updateTotalDurationIncr(id, duration);
    }

    @Override
    public void updateCourseTotalDurationDecr(Long id, int duration) {
        if (duration <= 0) {
            return;
        }
        courseMapper.updateTotalDurationDecr(id, duration);
    }

    @Override
    public void updateCourseStudentCountIncr(Long id, int count) {
        if (count <= 0) {
            return;
        }
        courseMapper.updateStudentCountIncr(id, count);
    }

    @Override
    public void updateCourseStudentCountDecr(Long id, int count) {
        if (count <= 0) {
            return;
        }
        courseMapper.updateStudentCountDecr(id, count);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyCourse(Long id) {
        // 1. 校验存在
        LmsCourseDO source = validateCourseExists(id);
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(source.getId());
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonListByCourseId(source.getId());

        // 2. 复制课程；名称超长时截断，扣除后缀与省略号（StrUtil.maxLength 超长时追加 "..."）的长度；课时数、总时长只统计已发布课时
        int nameMaxLength = LmsCourseDO.NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length() - "...".length();
        String name = StrUtil.maxLength(source.getName(), nameMaxLength) + COPY_NAME_SUFFIX;
        List<LmsCourseLessonDO> publishedLessons = filterList(lessons, item -> Boolean.TRUE.equals(item.getPublished()));
        int totalDuration = getSumValue(filterList(publishedLessons, item -> LmsLessonTypeEnum.isMedia(item.getType())),
                LmsCourseLessonDO::getDuration, Integer::sum, 0);
        LmsCourseDO course = BeanUtils.toBean(source, LmsCourseDO.class, item -> item.setId(null)
                .setName(name).setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setPublishTime(null).setUpcoming(Boolean.FALSE)
                .setLessonCount(publishedLessons.size()).setTotalDuration(totalDuration).setStudentCount(0).clean());
        courseMapper.insert(course);

        // 3.1 复制章节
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
    public void deleteCourse(Long id) {
        // 1.1 校验存在且未发布
        LmsCourseDO course = validateCourseExists(id);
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

        // 2.1 删除课程；按原状态删除，避免删除期间课程被发布
        int deleteCount = courseMapper.deleteByIdAndStatus(id, course.getStatus());
        if (deleteCount == 0) {
            throw exception(COURSE_STATUS_TRANSITION_INVALID);
        }
        // 2.2 删除大纲与收藏
        courseChapterService.deleteChapterListByCourseId(id);
        courseLessonService.deleteLessonListByCourseId(id);
        favoriteService.deleteFavoriteListByCourseId(id);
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
    public void validateCourseList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        Map<Long, LmsCourseDO> courseMap = getCourseMap(ids);
        ids.forEach(id -> {
            LmsCourseDO course = courseMap.get(id);
            if (course == null) {
                throw exception(COURSE_NOT_EXISTS);
            }
            if (ObjUtil.notEqual(course.getStatus(), LmsCourseStatusEnum.PUBLISHED.getStatus())) {
                throw exception(COURSE_NOT_PUBLISHED, course.getName());
            }
        });
    }

    @Override
    public LmsCourseDO getCourse(Long id) {
        return courseMapper.selectById(id);
    }

    @Override
    public PageResult<LmsCourseDO> getCatalogCoursePage(LmsPortalCoursePageReqVO pageReqVO, Long userId) {
        Set<Long> categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        Set<Long> userDeptIds = getUserDeptIds(userId);
        return courseMapper.selectPageByPublishedAndSelfLearning(pageReqVO, categoryIds, userDeptIds, LocalDateTime.now());
    }

    @Override
    public LmsCourseDO validateCatalogCourse(Long id, Long userId) {
        // 1.1 校验已发布且开放自主选课
        LmsCourseDO course = courseMapper.selectById(id);
        if (course == null || ObjUtil.notEqual(course.getStatus(), LmsCourseStatusEnum.PUBLISHED.getStatus())
                || Boolean.TRUE.equals(course.getDisableSelfLearning())) {
            throw exception(PORTAL_COURSE_NOT_OPEN);
        }
        // 1.2 校验已到上架时间；预告课程提前展示，不受限制
        boolean upcoming = Boolean.TRUE.equals(course.getUpcoming());
        if (!upcoming && course.getPublishTime() != null && course.getPublishTime().isAfter(LocalDateTime.now())) {
            throw exception(PORTAL_COURSE_NOT_OPEN);
        }
        // 2. 校验可见部门
        validateCourseVisible(course, userId);
        return course;
    }

    @Override
    public boolean isCourseUpcoming(LmsCourseDO course) {
        return Boolean.TRUE.equals(course.getUpcoming())
                && (course.getPublishTime() == null || course.getPublishTime().isAfter(LocalDateTime.now()));
    }

    @Override
    public void validateCourseVisible(LmsCourseDO course, Long userId) {
        if (CollUtil.isEmpty(course.getDeptIds())) {
            return;
        }
        Set<Long> userDeptIds = getUserDeptIds(userId);
        if (!CollUtil.containsAny(course.getDeptIds(), userDeptIds)) {
            throw exception(PORTAL_COURSE_OUT_OF_SCOPE);
        }
    }

    /**
     * 查询用户所在部门及其全部上级部门的编号
     *
     * @param userId 用户编号
     * @return 部门编号列表；用户没有部门时为空
     */
    private Set<Long> getUserDeptIds(Long userId) {
        AdminUserRespDTO user = adminUserApi.validateUser(userId);
        if (user.getDeptId() == null) {
            return Collections.emptySet();
        }
        List<DeptRespDTO> parentDepts = deptApi.getParentDeptList(user.getDeptId());
        Set<Long> deptIds = convertSet(parentDepts, DeptRespDTO::getId);
        deptIds.add(user.getDeptId());
        return deptIds;
    }

    @Override
    public PageResult<LmsCourseDO> getCoursePage(LmsCoursePageReqVO pageReqVO) {
        Set<Long> categoryIds = categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        return courseMapper.selectPage(pageReqVO, categoryIds);
    }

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
    public List<LmsCourseDO> getCatalogCourseListByLecturerIds(Collection<Long> lecturerIds, Long userId) {
        if (CollUtil.isEmpty(lecturerIds)) {
            return Collections.emptyList();
        }
        Set<Long> userDeptIds = getUserDeptIds(userId);
        return courseMapper.selectListByPublishedAndSelfLearningAndLecturerIds(lecturerIds, userDeptIds, LocalDateTime.now());
    }

    @Override
    public Long getCourseCountByCategoryId(Long categoryId) {
        return courseMapper.selectCountByCategoryId(categoryId);
    }

    @Override
    public Long getCourseCountByLecturerId(Long lecturerId) {
        return courseMapper.selectCountByLecturerId(lecturerId);
    }

    @Override
    public List<LmsCourseDO> getCourseListByName(String name) {
        return courseMapper.selectListByNameLike(name);
    }

    @Override
    public List<LmsCourseDO> getPublishedCourseList(int limit) {
        return courseMapper.selectListByPublished(limit);
    }

    @Override
    public Long getCourseCountByCertificateTemplateId(Long certificateTemplateId) {
        return courseMapper.selectCountByCertificateTemplateId(certificateTemplateId);
    }

    @Override
    public Long getCourseCountByStatus(Integer status) {
        return courseMapper.selectCountByStatus(status);
    }

}
