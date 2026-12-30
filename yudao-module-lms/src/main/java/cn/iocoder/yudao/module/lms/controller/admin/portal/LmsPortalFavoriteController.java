package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCourseRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsFavoriteDO;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.lecturer.LmsLecturerService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课程收藏")
@RestController
@RequestMapping("/lms/portal/favorite")
@Validated
public class LmsPortalFavoriteController {

    @Resource
    private LmsFavoriteService favoriteService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsLecturerService lecturerService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @PostMapping("/create")
    @Operation(summary = "收藏课程")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-course:query', 'lms:portal-favorite:query')")
    public CommonResult<Long> createFavorite(@RequestParam("courseId") Long courseId) {
        return success(favoriteService.createFavorite(courseId, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "取消收藏课程")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-course:query', 'lms:portal-favorite:query')")
    public CommonResult<Boolean> deleteFavorite(@RequestParam("courseId") Long courseId) {
        favoriteService.deleteFavorite(courseId, getLoginUserId());
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "查询我的课程收藏分页")
    @PreAuthorize("@ss.hasPermission('lms:portal-favorite:query')")
    public CommonResult<PageResult<LmsPortalCourseRespVO>> getFavoritePage(@Valid PageParam pageParam) {
        PageResult<LmsFavoriteDO> pageResult = favoriteService.getFavoritePage(pageParam, getLoginUserId());
        if (CollUtil.isEmpty(pageResult.getList())) {
            return success(PageResult.empty(pageResult.getTotal()));
        }
        return success(new PageResult<>(buildFavoriteCourseList(pageResult.getList(), getLoginUserId()), pageResult.getTotal()));
    }

    // ========== VO 拼装 ==========

    private List<LmsPortalCourseRespVO> buildFavoriteCourseList(List<LmsFavoriteDO> favorites, Long userId) {
        // 1. 查询课程、分类、讲师与本人的有效选课
        Set<Long> courseIds = convertSet(favorites, LmsFavoriteDO::getCourseId);
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(courseIds);
        Set<Long> categoryIds = convertSetByFlatMap(courseMap.values(), course -> CollUtil.emptyIfNull(course.getCategoryIds()).stream());
        Map<Long, LmsCategoryDO> categoryMap = categoryService.getCategoryMap(categoryIds);
        Set<Long> lecturerIds = convertSetByFlatMap(courseMap.values(), course -> CollUtil.emptyIfNull(course.getLecturerIds()).stream());
        Map<Long, LmsLecturerDO> lecturerMap = lecturerService.getLecturerMap(lecturerIds);
        Map<Long, Long> enrollmentIdMap = enrollmentService.getActiveEnrollmentIdMap(userId, courseIds);
        // 2. 按收藏顺序拼接数据；课程不存在时跳过，列表不返回富文本详情
        return convertList(favorites, favorite -> {
            LmsCourseDO course = courseMap.get(favorite.getCourseId());
            if (course == null) {
                return null;
            }
            List<LmsCategoryDO> categories = convertList(course.getCategoryIds(), categoryMap::get);
            List<LmsLecturerDO> lecturers = convertList(course.getLecturerIds(), lecturerMap::get);
            return BeanUtils.toBean(course, LmsPortalCourseRespVO.class)
                    .setDescription(null).setCategoryNames(convertList(categories, LmsCategoryDO::getName))
                    .setLecturerNames(convertList(lecturers, LmsLecturerDO::getName))
                    .setUpcoming(courseService.isCourseUpcoming(course))
                    .setFavorite(true).setEnrollmentId(enrollmentIdMap.get(course.getId()));
        });
    }

}
