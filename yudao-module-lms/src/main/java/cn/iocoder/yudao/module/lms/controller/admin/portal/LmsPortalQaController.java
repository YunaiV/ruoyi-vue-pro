package cn.iocoder.yudao.module.lms.controller.admin.portal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.service.teaching.LmsCourseQaService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 学习中心课程答疑")
@RestController
@RequestMapping("/lms/portal/qa")
@Validated
public class LmsPortalQaController {

    @Resource
    private LmsCourseQaService courseQaService;

    @GetMapping("/page")
    @Operation(summary = "获得课程答疑分页", description = "不包含已隐藏的提问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<PageResult<LmsCourseQaRespVO>> getQaPage(@Valid LmsPortalQaPageReqVO pageReqVO) {
        PageResult<LmsCourseQaDO> pageResult = courseQaService.getPortalQaPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(courseQaService.buildQaList(pageResult.getList()), pageResult.getTotal()));
    }

    @PostMapping("/create")
    @Operation(summary = "提问或追问")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Long> createQuestion(@Valid @RequestBody LmsPortalQaCreateReqVO createReqVO) {
        return success(courseQaService.createQuestion(getLoginUserId(), createReqVO));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除本人未被回复的提问")
    @Parameter(name = "id", description = "提问编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('lms:portal-catalog:query', 'lms:portal-plan:query', 'lms:portal-course:query')")
    public CommonResult<Boolean> deleteQuestion(@RequestParam("id") Long id) {
        courseQaService.deleteQuestion(getLoginUserId(), id);
        return success(true);
    }

}
