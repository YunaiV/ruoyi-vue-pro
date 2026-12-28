package cn.iocoder.yudao.module.lms.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import cn.iocoder.yudao.module.lms.controller.admin.home.vo.LmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.lms.service.home.LmsHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理后台 - LMS 培训首页")
@RestController
@RequestMapping("/lms/home")
@Validated
public class LmsHomeController {

    @Resource
    private LmsHomeService homeService;

    @GetMapping("/summary")
    @Operation(summary = "获得培训首页汇总")
    @PreAuthorize("@ss.hasPermission('lms:home:query')")
    public CommonResult<LmsHomeSummaryRespVO> getHomeSummary() {
        return success(homeService.getHomeSummary());
    }

}
