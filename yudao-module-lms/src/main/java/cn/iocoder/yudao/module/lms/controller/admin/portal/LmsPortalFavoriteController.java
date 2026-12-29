package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.lms.service.study.LmsFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课程收藏")
@RestController
@RequestMapping("/lms/portal/favorite")
@Validated
public class LmsPortalFavoriteController {

    @Resource
    private LmsFavoriteService favoriteService;

    @PostMapping("/create")
    @Operation(summary = "收藏课程")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-course:query')")
    public CommonResult<Long> createFavorite(@RequestParam("courseId") Long courseId) {
        return success(favoriteService.createFavorite(courseId, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "取消收藏课程")
    @Parameter(name = "courseId", description = "课程编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> deleteFavorite(@RequestParam("courseId") Long courseId) {
        favoriteService.deleteFavorite(courseId, getLoginUserId());
        return success(true);
    }

}
