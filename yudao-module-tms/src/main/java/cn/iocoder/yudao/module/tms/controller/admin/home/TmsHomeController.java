package cn.iocoder.yudao.module.tms.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeFinanceRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.tms.service.home.TmsHomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - TMS 首页")
@RestController
@RequestMapping("/tms/home")
@Validated
public class TmsHomeController {

    @Resource
    private TmsHomeService homeService;

    @GetMapping("/get-summary")
    @Operation(summary = "查询运营待办统计", description = "包含证照预警列表")
    @PreAuthorize("@ss.hasPermission('tms:home:query')")
    public CommonResult<TmsHomeSummaryRespVO> getHomeSummary() {
        return success(homeService.getHomeSummary());
    }

    @GetMapping("/get-finance-trend")
    @Operation(summary = "查询经营趋势")
    @Parameter(name = "months", description = "月数，包含本月", example = "6")
    @PreAuthorize("@ss.hasPermission('tms:home:finance')")
    public CommonResult<List<TmsHomeFinanceRespVO>> getFinanceTrend(
            @RequestParam(value = "months", defaultValue = "6")
            @Min(value = 1, message = "月数不能小于 1") @Max(value = 12, message = "月数不能超过 12") Integer months) {
        return success(homeService.getFinanceTrend(months));
    }

}
