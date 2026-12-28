package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课时作业")
@RestController
@RequestMapping("/lms/portal/homework")
@Validated
public class LmsPortalHomeworkController {

    @Resource
    private LmsHomeworkService homeworkService;

    @GetMapping("/get")
    @Operation(summary = "获得课时作业与历史提交")
    @Parameters({
            @Parameter(name = "id", description = "作业课时编号", required = true, example = "1024"),
            @Parameter(name = "enrollmentId", description = "选课编号", required = true, example = "1024")
    })
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<LmsPortalHomeworkRespVO> getHomework(@RequestParam("id") Long id,
                                                             @RequestParam("enrollmentId") Long enrollmentId) {
        return success(homeworkService.getMyHomework(getLoginUserId(), enrollmentId, id));
    }

    @PostMapping("/submit")
    @Operation(summary = "提交作业")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> submitHomework(@Valid @RequestBody LmsPortalHomeworkSubmitReqVO submitReqVO) {
        return success(homeworkService.submitHomework(getLoginUserId(), submitReqVO));
    }

}
