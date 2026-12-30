package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageBO;
import cn.iocoder.yudao.module.lms.service.course.bo.LmsCoursePackageExportRespBO;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertListByFlatMap;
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
    /**
     * 课程包内课程数据的条目名
     */
    private static final String PACKAGE_ENTRY_NAME = "course.json";
    /**
     * 课程包 course.json 的最大字节数：10 MB
     */
    // TODO @AI：我们不限制大小先；
    private static final long PACKAGE_MAX_SIZE = 10 * 1024 * 1024;
    /**
     * 读取课程包的缓冲区字节数
     */
    // TODO @AI：我们不限制大小先；
    private static final int PACKAGE_READ_BUFFER_SIZE = 8192;
    /**
     * 课程名称去除非法字符后为空时，课程包使用的默认文件名
     */
    // TODO @AI：我们不限制大小先；
    private static final String PACKAGE_DEFAULT_FILE_NAME = "course";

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
    public LmsCoursePackageExportRespBO exportCoursePackage(Long id) {
        // 1. 校验存在
        LmsCourseDO course = validateCourseExists(id);
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(id);
        Map<Long, List<LmsCourseLessonDO>> lessonMap = courseLessonService.getLessonListMapByCourseId(id);

        // 2.1 构建课程包
        List<LmsCoursePackageBO.Chapter> packageChapters = BeanUtils.toBean(chapters, LmsCoursePackageBO.Chapter.class);
        for (int i = 0; i < chapters.size(); i++) {
            List<LmsCourseLessonDO> lessons = lessonMap.getOrDefault(chapters.get(i).getId(), Collections.emptyList());
            packageChapters.get(i).setLessons(BeanUtils.toBean(lessons, LmsCoursePackageBO.Lesson.class));
        }
        LmsCoursePackageBO coursePackage = BeanUtils.toBean(course, LmsCoursePackageBO.class, item -> item
                .setSchemaVersion(LmsCoursePackageBO.SCHEMA_VERSION)
                .setAttachments(BeanUtils.toBean(CollUtil.emptyIfNull(course.getAttachments()), LmsCoursePackageBO.Attachment.class))
                .setChapters(packageChapters));
        // 2.2 压缩为 ZIP
        byte[] content = writeCoursePackage(JsonUtils.toJsonByte(coursePackage));
        String fileName = StrUtil.blankToDefault(StrUtil.removeAll(course.getName(), '\r', '\n', '/', '\\'),
                PACKAGE_DEFAULT_FILE_NAME) + ".zip";
        LmsCoursePackageExportRespBO respBO = new LmsCoursePackageExportRespBO();
        respBO.setFileName(fileName);
        respBO.setContent(content);
        return respBO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long importCoursePackage(InputStream inputStream) {
        // 1.1 读取并解析课程包
        LmsCoursePackageBO coursePackage = parseCoursePackage(readCoursePackage(inputStream));
        // 1.2 校验课程包内容
        validateCoursePackage(coursePackage);

        // 2.1 构建课时，按章节分组；课时数、总时长只统计已发布课时
        List<LmsCoursePackageBO.Chapter> packageChapters = CollUtil.emptyIfNull(coursePackage.getChapters());
        List<List<LmsCourseLessonDO>> chapterLessons = convertList(packageChapters, chapter ->
                BeanUtils.toBean(CollUtil.emptyIfNull(chapter.getLessons()), LmsCourseLessonDO.class, this::cleanImportLesson));
        List<LmsCourseLessonDO> lessons = convertListByFlatMap(chapterLessons, List::stream);
        List<LmsCourseLessonDO> publishedLessons = filterList(lessons, item -> Boolean.TRUE.equals(item.getPublished()));
        int totalDuration = getSumValue(filterList(publishedLessons, item -> LmsLessonTypeEnum.isMedia(item.getType())),
                LmsCourseLessonDO::getDuration, Integer::sum, 0);
        // 2.2 插入课程，初始为草稿；跨环境不存在或已停用的关联被忽略
        LmsCourseDO course = buildImportCourse(coursePackage)
                .setLessonCount(publishedLessons.size()).setTotalDuration(totalDuration);
        courseMapper.insert(course);

        // 3.1 插入章节
        List<LmsCourseChapterDO> chapters = new ArrayList<>(packageChapters.size());
        for (int i = 0; i < packageChapters.size(); i++) {
            LmsCoursePackageBO.Chapter chapter = packageChapters.get(i);
            chapters.add(new LmsCourseChapterDO().setCourseId(course.getId()).setName(chapter.getName())
                    .setDescription(StrUtil.nullToEmpty(chapter.getDescription()))
                    .setSort(ObjUtil.defaultIfNull(chapter.getSort(), i)));
        }
        courseChapterService.createChapterList(chapters);
        // 3.2 插入课时
        for (int i = 0; i < chapters.size(); i++) {
            Long chapterId = chapters.get(i).getId();
            List<LmsCourseLessonDO> items = chapterLessons.get(i);
            for (int j = 0; j < items.size(); j++) {
                LmsCourseLessonDO lesson = items.get(j);
                lesson.setCourseId(course.getId()).setChapterId(chapterId).setSort(ObjUtil.defaultIfNull(lesson.getSort(), j));
            }
        }
        courseLessonService.createLessonList(lessons);
        return course.getId();
    }

    /**
     * 将 course.json 压缩为课程包 ZIP
     *
     * @param json course.json 内容
     * @return ZIP 内容
     */
    private static byte[] writeCoursePackage(byte[] json) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            zipOutputStream.putNextEntry(new ZipEntry(PACKAGE_ENTRY_NAME));
            zipOutputStream.write(json);
            zipOutputStream.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return outputStream.toByteArray();
    }

    /**
     * 读取课程包 ZIP 中的 course.json；流式读取，不解压到磁盘，忽略其它条目，避免 Zip Slip
     *
     * @param inputStream 课程包 ZIP 文件流
     * @return course.json 内容
     */
    private static byte[] readCoursePackage(InputStream inputStream) {
        try (ZipInputStream zipInputStream = new ZipInputStream(inputStream, StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zipInputStream.getNextEntry(); entry != null; entry = zipInputStream.getNextEntry()) {
                if (entry.isDirectory() || ObjUtil.notEqual(entry.getName(), PACKAGE_ENTRY_NAME)) {
                    continue;
                }
                return readCoursePackageEntry(zipInputStream);
            }
        } catch (IOException e) {
            throw exception(COURSE_PACKAGE_INVALID, "无法读取 ZIP 文件");
        }
        throw exception(COURSE_PACKAGE_INVALID, "缺少 " + PACKAGE_ENTRY_NAME);
    }

    /**
     * 读取 ZIP 当前条目的内容；累计超过上限时中止，避免压缩炸弹
     *
     * @param inputStream ZIP 当前条目的输入流
     * @return 条目内容
     * @throws IOException 读取失败
     */
    private static byte[] readCoursePackageEntry(InputStream inputStream) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        byte[] buffer = new byte[PACKAGE_READ_BUFFER_SIZE];
        long total = 0;
        for (int length = inputStream.read(buffer); length != -1; length = inputStream.read(buffer)) {
            total += length;
            if (total > PACKAGE_MAX_SIZE) {
                throw exception(COURSE_PACKAGE_TOO_LARGE);
            }
            outputStream.write(buffer, 0, length);
        }
        return outputStream.toByteArray();
    }

    /**
     * 解析 course.json
     *
     * @param json course.json 内容
     * @return 课程包
     */
    private static LmsCoursePackageBO parseCoursePackage(byte[] json) {
        LmsCoursePackageBO coursePackage;
        try {
            coursePackage = JsonUtils.parseObject(json, LmsCoursePackageBO.class);
        } catch (RuntimeException e) {
            throw exception(COURSE_PACKAGE_INVALID, PACKAGE_ENTRY_NAME + " 解析失败");
        }
        if (coursePackage == null) {
            throw exception(COURSE_PACKAGE_INVALID, PACKAGE_ENTRY_NAME + " 内容为空");
        }
        return coursePackage;
    }

    /**
     * 校验课程包内容：课程名称、章节名称、课时名称不能为空，课时类型有效
     *
     * @param coursePackage 课程包
     */
    @VisibleForTesting
    void validateCoursePackage(LmsCoursePackageBO coursePackage) {
        if (StrUtil.isBlank(coursePackage.getName())) {
            throw exception(COURSE_PACKAGE_INVALID, "课程名称不能为空");
        }
        CollUtil.emptyIfNull(coursePackage.getChapters()).forEach(chapter -> {
            if (chapter == null || StrUtil.isBlank(chapter.getName())) {
                throw exception(COURSE_PACKAGE_INVALID, "章节名称不能为空");
            }
            CollUtil.emptyIfNull(chapter.getLessons()).forEach(lesson -> {
                if (lesson == null || StrUtil.isBlank(lesson.getName())) {
                    throw exception(COURSE_PACKAGE_INVALID, StrUtil.format("章节【{}】存在名称为空的课时", chapter.getName()));
                }
                if (!ArrayUtil.contains(LmsLessonTypeEnum.ARRAYS, lesson.getType())) {
                    throw exception(COURSE_PACKAGE_INVALID, StrUtil.format("课时【{}】的类型无效", lesson.getName()));
                }
            });
        });
    }

    /**
     * 构建导入的课程，初始为草稿；选填字段没有填写时使用默认值
     *
     * @param coursePackage 课程包
     * @return 课程
     */
    private LmsCourseDO buildImportCourse(LmsCoursePackageBO coursePackage) {
        List<LmsCourseDO.Attachment> attachments = BeanUtils.toBean(
                CollUtil.emptyIfNull(coursePackage.getAttachments()), LmsCourseDO.Attachment.class);
        return BeanUtils.toBean(coursePackage, LmsCourseDO.class, course -> course
                .setName(StrUtil.sub(coursePackage.getName().trim(), 0, LmsCourseDO.NAME_MAX_LENGTH))
                .setCategoryIds(filterEnableIds(coursePackage.getCategoryIds(), categoryService::getCategoryMap, LmsCategoryDO::getStatus))
                .setLecturerIds(filterEnableIds(coursePackage.getLecturerIds(), lecturerService::getLecturerMap, LmsLecturerDO::getStatus))
                .setDeptIds(filterEnableIds(coursePackage.getDeptIds(), deptApi::getDeptMap, DeptRespDTO::getStatus))
                .setCoverUrl(StrUtil.nullToEmpty(coursePackage.getCoverUrl()))
                .setIntroduction(StrUtil.nullToEmpty(coursePackage.getIntroduction()))
                .setDescription(StrUtil.nullToEmpty(coursePackage.getDescription()))
                .setStatus(LmsCourseStatusEnum.DRAFT.getStatus()).setPublishTime(null).setUpcoming(Boolean.FALSE)
                .setDisableSelfLearning(ObjUtil.defaultIfNull(coursePackage.getDisableSelfLearning(), Boolean.FALSE))
                .setSequential(ObjUtil.defaultIfNull(coursePackage.getSequential(), Boolean.FALSE))
                .setAllowDrag(ObjUtil.defaultIfNull(coursePackage.getAllowDrag(), Boolean.TRUE))
                .setAllowSpeed(ObjUtil.defaultIfNull(coursePackage.getAllowSpeed(), Boolean.TRUE))
                .setRequireAcknowledgement(ObjUtil.defaultIfNull(coursePackage.getRequireAcknowledgement(), Boolean.FALSE))
                .setAcknowledgementText(StrUtil.nullToEmpty(coursePackage.getAcknowledgementText()))
                .setRequireSignOff(ObjUtil.defaultIfNull(coursePackage.getRequireSignOff(), Boolean.FALSE))
                .setCredit(ObjUtil.defaultIfNull(coursePackage.getCredit(), BigDecimal.ZERO))
                .setCertificateTemplateId(getImportCertificateTemplateId(coursePackage.getCertificateTemplateId()))
                .setCertificateValidDays(ObjUtil.defaultIfNull(coursePackage.getCertificateValidDays(), 0))
                .setStudentCount(0)
                .setAttachments(attachments)
                .setSort(ObjUtil.defaultIfNull(coursePackage.getSort(), 0)));
    }

    /**
     * 过滤出存在且启用的关联编号，并去重；用于跨环境导入
     *
     * @param ids        关联编号列表
     * @param mapFunc    查询关联 Map 的方法
     * @param statusFunc 获取关联状态的方法
     * @return 存在且启用的关联编号列表
     */
    private static <T> List<Long> filterEnableIds(List<Long> ids, Function<Collection<Long>, Map<Long, T>> mapFunc,
                                                  Function<T, Integer> statusFunc) {
        List<Long> distinctIds = CollUtil.distinct(filterList(CollUtil.emptyIfNull(ids), Objects::nonNull));
        if (CollUtil.isEmpty(distinctIds)) {
            return new ArrayList<>();
        }
        Map<Long, T> map = mapFunc.apply(distinctIds);
        return filterList(distinctIds, id -> {
            T item = map.get(id);
            return item != null && CommonStatusEnum.isEnable(statusFunc.apply(item));
        });
    }

    /**
     * 获取导入课程的证书模板编号：模板存在时保留，否则为 0 不发证
     *
     * @param certificateTemplateId 课程包中的证书模板编号
     * @return 证书模板编号
     */
    private Long getImportCertificateTemplateId(Long certificateTemplateId) {
        if (certificateTemplateId == null || certificateTemplateId <= 0) {
            return 0L;
        }
        return certificateTemplateService.getCertificateTemplate(certificateTemplateId) != null ? certificateTemplateId : 0L;
    }

    /**
     * 清洗导入的课时，与课时表单保存的规则一致：按类型只保留有效字段；作业课时不支持试看，也没有时长；仅作业课时可提交即完课
     *
     * @param lesson 课时
     */
    private void cleanImportLesson(LmsCourseLessonDO lesson) {
        boolean file = LmsLessonTypeEnum.isFile(lesson.getType());
        boolean link = LmsLessonTypeEnum.LINK.getType().equals(lesson.getType());
        boolean homework = LmsLessonTypeEnum.HOMEWORK.getType().equals(lesson.getType());
        lesson.setUrl(file || link ? StrUtil.nullToEmpty(lesson.getUrl()) : "")
                .setContent(file || link ? "" : StrUtil.nullToEmpty(lesson.getContent()))
                .setDuration(homework ? 0 : ObjUtil.defaultIfNull(lesson.getDuration(), 0))
                .setInstructorNotes(StrUtil.nullToEmpty(lesson.getInstructorNotes()))
                .setPublished(ObjUtil.defaultIfNull(lesson.getPublished(), Boolean.TRUE))
                .setPreview(lesson.getPreview() == null || homework ? Boolean.FALSE : lesson.getPreview())
                .setCompleteOnSubmit(homework ? ObjUtil.defaultIfNull(lesson.getCompleteOnSubmit(), Boolean.FALSE) : Boolean.FALSE);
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
    public List<LmsCourseDO> searchCatalogCourseList(String keyword, Long userId, int limit) {
        Set<Long> userDeptIds = getUserDeptIds(userId);
        return courseMapper.selectSearchListByPublishedAndSelfLearning(keyword, userDeptIds, LocalDateTime.now(), limit);
    }

    @Override
    public List<Long> getVisibleCatalogCourseIdList(Long userId) {
        Set<Long> userDeptIds = getUserDeptIds(userId);
        List<LmsCourseDO> courses = courseMapper.selectListByPublishedAndSelfLearning(userDeptIds, LocalDateTime.now());
        // 排除即将上线预告中的课程，其课时尚未开放
        return convertList(courses, LmsCourseDO::getId, course -> !isCourseUpcoming(course));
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
