package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCourseRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalLecturerPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanScheduleService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心选课报名")
@RestController
@RequestMapping("/lms/portal/catalog")
@Validated
public class LmsPortalCatalogController {

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsFavoriteService favoriteService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanScheduleService scheduleService;

    @GetMapping("/course-page")
    @Operation(summary = "查询开放选课的课程分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<PageResult<LmsPortalCourseRespVO>> getCoursePage(@Valid LmsPortalCoursePageReqVO pageReqVO) {
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildCourseList(pageResult.getList(), getLoginUserId()), pageResult.getTotal()));
    }

    @GetMapping("/get-course")
    @Operation(summary = "查询开放选课的课程详情", description = "用于选课前预览，不包含讲师备注与课时内容")
    @Parameter(name = "id", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsPortalCourseRespVO> getCourse(@RequestParam("id") Long id) {
        LmsCourseDO course = courseService.validateCatalogCourse(id, getLoginUserId());
        return success(buildCourseDetail(course, getLoginUserId()));
    }

    @GetMapping("/get-lesson-preview")
    @Operation(summary = "试看课程课时", description = "仅支持开放选课课程中已发布且开启试看的课时，不包含讲师备注")
    @Parameters({
            @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024"),
            @Parameter(name = "lessonId", description = "课时编号", required = true, example = "2048")
    })
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsCourseLessonRespVO> getLessonPreview(@RequestParam("courseId") Long courseId,
                                                                @RequestParam("lessonId") Long lessonId) {
        courseService.validateCatalogCourse(courseId, getLoginUserId());
        LmsCourseLessonDO lesson = courseLessonService.validatePreviewLesson(courseId, lessonId);
        // 讲师备注严禁返回学员端
        return success(BeanUtils.toBean(lesson, LmsCourseLessonRespVO.class, respVO -> respVO.setInstructorNotes(null)));
    }

    @GetMapping("/lecturer-page")
    @Operation(summary = "查询启用中的讲师分页", description = "不包含联系电话、后台用户编号")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<PageResult<LmsLecturerRespVO>> getLecturerPage(@Valid LmsPortalLecturerPageReqVO pageReqVO) {
        PageResult<LmsLecturerDO> pageResult = lecturerService.getCatalogLecturerPage(pageReqVO);
        Map<Long, Integer> courseCountMap = lecturerService.getCatalogCourseCountMap(
                convertSet(pageResult.getList(), LmsLecturerDO::getId), getLoginUserId());
        return success(new PageResult<>(convertList(pageResult.getList(), lecturer ->
                buildPortalLecturer(lecturer, courseCountMap.getOrDefault(lecturer.getId(), 0))), pageResult.getTotal()));
    }

    @GetMapping("/get-lecturer")
    @Operation(summary = "查询启用中的讲师详情", description = "用于讲师主页，不包含联系电话、后台用户编号")
    @Parameter(name = "id", description = "讲师编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsLecturerRespVO> getLecturer(@RequestParam("id") Long id) {
        LmsLecturerDO lecturer = lecturerService.validateCatalogLecturer(id);
        Map<Long, Integer> courseCountMap = lecturerService.getCatalogCourseCountMap(Collections.singleton(id), getLoginUserId());
        return success(buildPortalLecturer(lecturer, courseCountMap.getOrDefault(id, 0)));
    }

    @PostMapping("/join-course")
    @Operation(summary = "自主选课", description = "返回选课编号")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-favorite:query')")
    public CommonResult<Long> joinCourse(@RequestParam("courseId") Long courseId) {
        return success(enrollmentService.joinCourse(courseId, getLoginUserId()));
    }

    @GetMapping("/plan-page")
    @Operation(summary = "查询开放报名的计划分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<PageResult<LmsPortalPlanCatalogRespVO>> getPlanPage(@Valid LmsPortalPlanCatalogPageReqVO pageReqVO) {
        PageResult<LmsPlanDO> pageResult = planUserService.getCatalogPlanPage(pageReqVO, getLoginUserId());
        return success(new PageResult<>(buildPlanList(pageResult.getList(), getLoginUserId()), pageResult.getTotal()));
    }

    @GetMapping("/get-plan")
    @Operation(summary = "查询开放报名的计划详情", description = "用于报名前预览，不包含参会链接")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsPortalPlanCatalogRespVO> getPlan(@RequestParam("id") Long id) {
        LmsPlanDO plan = planUserService.validateCatalogPlan(id, getLoginUserId());
        return success(buildPlanDetail(plan, getLoginUserId()));
    }

    @PostMapping("/enroll-plan")
    @Operation(summary = "自助报名")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<Boolean> enrollPlan(@RequestParam("planId") Long planId) {
        planUserService.enrollPlan(planId, getLoginUserId());
        return success(true);
    }

    @PutMapping("/quit-plan")
    @Operation(summary = "自助退班")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<Boolean> quitPlan(@RequestParam("planId") Long planId) {
        planUserService.quitPlan(planId, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalCourseRespVO> buildCourseList(List<LmsCourseDO> list, Long userId) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询分类、讲师与本人的收藏、选课
        Set<Long> categoryIds = convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getCategoryIds()).stream());
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(categoryIds);
        Set<Long> lecturerIds = convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getLecturerIds()).stream());
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(lecturerIds);
        Set<Long> favoriteIds = favoriteService.getFavoriteCourseIds(userId);
        Map<Long, Long> enrollmentIdMap = enrollmentService.getSelfEnrollmentIdMap(userId, convertSet(list, LmsCourseDO::getId));
        // 2. 拼接数据；列表不返回富文本详情
        return convertList(list, course -> {
            List<LmsCategoryDO> categories = convertList(course.getCategoryIds(), categoryMap::get);
            List<LmsLecturerDO> lecturers = convertList(course.getLecturerIds(), lecturerMap::get);
            return BeanUtils.toBean(course, LmsPortalCourseRespVO.class)
                    .setDescription(null).setCategoryNames(convertList(categories, LmsCategoryDO::getName))
                    .setLecturerNames(convertList(lecturers, LmsLecturerDO::getName))
                    .setUpcoming(courseService.isCourseUpcoming(course))
                    .setFavorite(favoriteIds.contains(course.getId())).setEnrollmentId(enrollmentIdMap.get(course.getId()));
        });
    }

    private LmsPortalCourseRespVO buildCourseDetail(LmsCourseDO course, Long userId) {
        // 1. 查询分类、讲师、大纲与本人的收藏、选课
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(course.getCategoryIds());
        List<LmsCategoryDO> categories = convertList(course.getCategoryIds(), categoryMap::get);
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(course.getLecturerIds());
        List<LmsLecturerDO> lecturers = convertList(course.getLecturerIds(), lecturerMap::get);
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(course.getId());
        Map<Long, List<LmsCourseLessonDO>> lessonMap = courseLessonService.getPublishedLessonListMapByCourseId(course.getId());
        Set<Long> favoriteIds = favoriteService.getFavoriteCourseIds(userId);
        Map<Long, Long> enrollmentIdMap = enrollmentService.getSelfEnrollmentIdMap(userId, Collections.singleton(course.getId()));
        // 2. 拼接数据
        return BeanUtils.toBean(course, LmsPortalCourseRespVO.class)
                .setCategoryNames(convertList(categories, LmsCategoryDO::getName))
                .setHasCertificate(course.getCertificateTemplateId() != null && course.getCertificateTemplateId() > 0)
                .setUpcoming(courseService.isCourseUpcoming(course))
                .setFavorite(favoriteIds.contains(course.getId()))
                .setEnrollmentId(enrollmentIdMap.get(course.getId()))
                .setLecturers(convertList(lecturers, lecturer -> buildPortalLecturer(lecturer, null)))
                // 课时只返回已发布课时的摘要，不返回讲师备注与课时内容
                .setChapters(BeanUtils.toBean(chapters, LmsCourseChapterRespVO.class, chapter ->
                        chapter.setLessons(convertList(lessonMap.get(chapter.getId()), lesson -> new LmsCourseLessonRespVO()
                                .setId(lesson.getId()).setChapterId(lesson.getChapterId()).setName(lesson.getName())
                                .setType(lesson.getType()).setDuration(lesson.getDuration()).setSort(lesson.getSort())
                                .setPreview(Boolean.TRUE.equals(lesson.getPreview()))))));
    }

    private static LmsLecturerRespVO buildPortalLecturer(LmsLecturerDO lecturer, Integer courseCount) {
        // 讲师信息学员可见，只返回公开字段；严禁返回联系电话、后台用户编号、状态等管理端字段
        return new LmsLecturerRespVO().setId(lecturer.getId()).setName(lecturer.getName())
                .setPosition(lecturer.getPosition()).setAvatar(lecturer.getAvatar())
                .setIntroduction(lecturer.getIntroduction()).setCourseCount(courseCount);
    }

    private List<LmsPortalPlanCatalogRespVO> buildPlanList(List<LmsPlanDO> list, Long userId) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询本人报名情况
        Map<Long, LmsPlanUserDO> planUserMap = planUserService.getPlanUserMap(userId, convertSet(list, LmsPlanDO::getId));
        // 2. 拼接数据；列表不返回图文详情
        return convertList(list, plan -> buildPlan(plan, planUserMap.get(plan.getId())).setContent(null));
    }

    private LmsPortalPlanCatalogRespVO buildPlanDetail(LmsPlanDO plan, Long userId) {
        // 1. 查询课程、未取消的排课与本人报名情况
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(Collections.singleton(plan.getId()));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(planCourses, LmsPlanCourseDO::getCourseId));
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleListByPlanIds(Collections.singleton(plan.getId()));
        List<LmsPlanScheduleDO> normalSchedules = filterList(schedules,
                schedule -> LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus()));
        LmsPlanUserDO planUser = planUserService.getPlanUserByPlanIdAndUserId(plan.getId(), userId);
        // 2. 拼接数据
        return buildPlan(plan, planUser)
                .setCourses(BeanUtils.toBean(planCourses, LmsPortalPlanCatalogRespVO.Course.class, planCourse ->
                        MapUtils.findAndThen(courseMap, planCourse.getCourseId(), course -> planCourse
                                .setCourseName(course.getName()).setLessonCount(course.getLessonCount())
                                .setCredit(course.getCredit()))))
                .setSchedules(BeanUtils.toBean(normalSchedules, LmsPortalPlanCatalogRespVO.Schedule.class));
    }

    private static LmsPortalPlanCatalogRespVO buildPlan(LmsPlanDO plan, LmsPlanUserDO planUser) {
        LmsPortalPlanCatalogRespVO respVO = BeanUtils.toBean(plan, LmsPortalPlanCatalogRespVO.class)
                .setEnrollEndTime(ObjUtil.defaultIfNull(plan.getEnrollEndTime(), plan.getEndTime()));
        if (planUser != null) {
            respVO.setPlanUserStatus(planUser.getStatus()).setPlanUserSource(planUser.getSource());
        }
        return respVO;
    }

}
