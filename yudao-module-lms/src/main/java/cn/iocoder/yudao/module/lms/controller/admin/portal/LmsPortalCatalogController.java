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

// TODO @AI：是不是要拆分下噢？然后后缀 portal/catalog ？
@Tag(name = "管理后台 - LMS 学习中心选课报名")
@RestController
@RequestMapping("/lms/portal")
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

    // ========== 课程 ==========

    @GetMapping("/catalog/course-page")
    @Operation(summary = "获得开放选课的课程分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<PageResult<LmsPortalCourseRespVO>> getCoursePage(@Valid LmsPortalCoursePageReqVO pageReqVO) {
        PageResult<LmsCourseDO> pageResult = courseService.getCatalogCoursePage(pageReqVO);
        List<LmsCourseDO> list = pageResult.getList();
        Set<Long> courseIds = convertSet(list, LmsCourseDO::getId);
        // 1. 查询分类、讲师与本人的收藏、选课
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(convertSet(list, LmsCourseDO::getCategoryId));
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(
                convertSetByFlatMap(list, course -> CollUtil.emptyIfNull(course.getLecturerIds()).stream()));
        Set<Long> favoriteIds = favoriteService.getFavoriteCourseIds(getLoginUserId());
        Map<Long, Long> enrollmentIdMap = enrollmentService.getSelfEnrollmentIdMap(getLoginUserId(), courseIds);
        // 2. 拼接数据；列表不返回富文本详情
        return success(new PageResult<>(convertList(list, course -> {
            LmsPortalCourseRespVO respVO = BeanUtils.toBean(course, LmsPortalCourseRespVO.class);
            MapUtils.findAndThen(categoryMap, course.getCategoryId(), category -> respVO.setCategoryName(category.getName()));
            List<LmsLecturerDO> lecturers = convertList(course.getLecturerIds(), lecturerMap::get);
            return respVO.setDescription(null)
                    .setLecturerNames(convertList(lecturers, LmsLecturerDO::getName))
                    .setFavorite(favoriteIds.contains(course.getId()))
                    .setEnrollmentId(enrollmentIdMap.get(course.getId()));
        }), pageResult.getTotal()));
    }

    @GetMapping("/catalog/get-course")
    @Operation(summary = "获得开放选课的课程详情", description = "用于选课前预览，不包含讲师备注与课时内容")
    @Parameter(name = "id", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsPortalCourseRespVO> getCourse(@RequestParam("id") Long id) {
        // 1. 查询课程、讲师与大纲
        LmsCourseDO course = courseService.validateCatalogCourse(id);
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(course.getLecturerIds());
        List<LmsLecturerDO> lecturers = convertList(course.getLecturerIds(), lecturerMap::get);
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterList(id);
        Map<Long, List<LmsCourseLessonDO>> lessonMap = courseLessonService.getLessonListMapByCourseId(id);
        // 2. 拼接数据
        LmsPortalCourseRespVO respVO = BeanUtils.toBean(course, LmsPortalCourseRespVO.class);
        respVO.setHasCertificate(course.getCertificateTemplateId() != null && course.getCertificateTemplateId() > 0);
        respVO.setFavorite(favoriteService.getFavoriteCourseIds(getLoginUserId()).contains(id));
        respVO.setEnrollmentId(enrollmentService.getSelfEnrollmentIdMap(getLoginUserId(), Collections.singleton(id)).get(id));
        // 讲师信息学员可见，不返回联系电话、后台用户编号
        respVO.setLecturers(convertList(lecturers, lecturer -> new LmsLecturerRespVO().setId(lecturer.getId())
                .setName(lecturer.getName()).setPosition(lecturer.getPosition())
                .setAvatar(lecturer.getAvatar()).setIntroduction(lecturer.getIntroduction())));
        // 课时只返回摘要，不返回讲师备注与课时内容
        respVO.setChapters(BeanUtils.toBean(chapters, LmsCourseChapterRespVO.class, chapter ->
                chapter.setLessons(convertList(lessonMap.get(chapter.getId()), lesson -> new LmsCourseLessonRespVO()
                        .setId(lesson.getId()).setChapterId(lesson.getChapterId()).setName(lesson.getName())
                        .setType(lesson.getType()).setDuration(lesson.getDuration()).setSort(lesson.getSort())))));
        return success(respVO);
    }

    @PostMapping("/catalog/join-course")
    @Operation(summary = "自主选课", description = "返回选课编号")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<Long> joinCourse(@RequestParam("courseId") Long courseId) {
        return success(enrollmentService.joinCourse(getLoginUserId(), courseId));
    }

    @PostMapping("/favorite/toggle")
    @Operation(summary = "收藏或取消收藏", description = "返回操作后是否已收藏")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> toggleFavorite(@RequestParam("courseId") Long courseId) {
        return success(favoriteService.toggleFavorite(getLoginUserId(), courseId));
    }

    // ========== 培训计划 ==========

    @GetMapping("/catalog/plan-page")
    @Operation(summary = "获得开放报名的计划分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<PageResult<LmsPortalPlanCatalogRespVO>> getPlanPage(@Valid LmsPortalPlanCatalogPageReqVO pageReqVO) {
        PageResult<LmsPlanDO> pageResult = planUserService.getCatalogPlanPage(getLoginUserId(), pageReqVO);
        Map<Long, LmsPlanUserDO> planUserMap = planUserService.getPlanUserMap(getLoginUserId(),
                convertSet(pageResult.getList(), LmsPlanDO::getId));
        return success(new PageResult<>(convertList(pageResult.getList(),
                plan -> buildPlan(plan, planUserMap.get(plan.getId())).setContent(null)), pageResult.getTotal())); // 列表不返回图文详情
    }

    @GetMapping("/catalog/get-plan")
    @Operation(summary = "获得开放报名的计划详情", description = "用于报名前预览，不包含参会链接")
    @Parameter(name = "id", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<LmsPortalPlanCatalogRespVO> getPlan(@RequestParam("id") Long id) {
        // 1. 查询计划、课程、排课与本人报名情况
        LmsPlanDO plan = planUserService.validateCatalogPlan(getLoginUserId(), id);
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseList(Collections.singleton(id));
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(planCourses, LmsPlanCourseDO::getCourseId));
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleList(Collections.singleton(id));
        List<LmsPlanScheduleDO> normalSchedules = filterList(schedules,
                schedule -> LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus()));
        LmsPlanUserDO planUser = planUserService.getPlanUser(id, getLoginUserId());
        // 2. 拼接数据
        LmsPortalPlanCatalogRespVO respVO = buildPlan(plan, planUser);
        respVO.setCourses(BeanUtils.toBean(planCourses, LmsPortalPlanCatalogRespVO.Course.class, courseVO ->
                MapUtils.findAndThen(courseMap, courseVO.getCourseId(), course -> {
                    courseVO.setCourseName(course.getName());
                    courseVO.setLessonCount(course.getLessonCount());
                    courseVO.setCredit(course.getCredit());
                })));
        respVO.setSchedules(BeanUtils.toBean(normalSchedules, LmsPortalPlanCatalogRespVO.Schedule.class));
        return success(respVO);
    }

    private static LmsPortalPlanCatalogRespVO buildPlan(LmsPlanDO plan, LmsPlanUserDO planUser) {
        LmsPortalPlanCatalogRespVO respVO = BeanUtils.toBean(plan, LmsPortalPlanCatalogRespVO.class);
        respVO.setEnrollEndTime(ObjUtil.defaultIfNull(plan.getEnrollEndTime(), plan.getEndTime()));
        if (planUser != null) {
            respVO.setPlanUserStatus(planUser.getStatus());
            respVO.setPlanUserSource(planUser.getSource());
        }
        return respVO;
    }

    @PostMapping("/catalog/enroll-plan")
    @Operation(summary = "自助报名")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<Boolean> enrollPlan(@RequestParam("planId") Long planId) {
        planUserService.enrollPlan(getLoginUserId(), planId);
        return success(true);
    }

    @PutMapping("/catalog/quit-plan")
    @Operation(summary = "自助退班")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:portal-catalog:query')")
    public CommonResult<Boolean> quitPlan(@RequestParam("planId") Long planId) {
        planUserService.quitPlan(getLoginUserId(), planId);
        return success(true);
    }

}
