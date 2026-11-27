package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AJ 大屏")
@RestController
@RequestMapping("/report/aj/dashboard")
@Validated
public class AjDashboardController {

    @Resource
    private AjDashboardService dashboardService;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ 大屏详情", description = "报表目录里没有该编码、或大屏尚未保存时，返回所有属性为空的对象（同源）")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "sales_screen")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<AjDashboardObjectVO> getDashboard(@RequestParam("reportCode") String reportCode) {
        return success(dashboardService.getDashboard(reportCode));
    }

    @PostMapping("/save")
    @Operation(summary = "保存 AJ 大屏设计", description = "整组替换该报表的全部组件；带主表版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:design')")
    public CommonResult<Integer> saveDashboard(@Valid @RequestBody AjDashboardObjectVO objectVO) {
        return success(dashboardService.saveDashboard(objectVO));
    }

    @PostMapping("/get-data")
    @Operation(summary = "获取 AJ 大屏单个图层的数据", description = "返回数据行数组（同源）")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<List<Map<String, Object>>> getChartData(@RequestBody AjDashboardChartReqVO reqVO) {
        return success(dashboardService.getChartDataList(reqVO));
    }

    @PostMapping("/get-data-page")
    @Operation(summary = "分页获取 AJ 大屏表格组件的数据",
            description = "只支持表格组件；contextData 带 pageNo、pageSize，返回当页数据行和真实总数，不补全时间轴")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<PageResult<Map<String, Object>>> getChartDataPage(@RequestBody AjDashboardChartReqVO reqVO) {
        return success(dashboardService.getChartDataPage(reqVO));
    }

    @GetMapping("/export")
    @Operation(summary = "导出 AJ 大屏", description = "返回 ZIP 文件流")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "sales_screen")
    @Parameter(name = "showDataSet", description = "0 不含数据集；默认 1 含数据集，保留引用、不带定义；2 完整包，附带数据集定义，另需数据集查询权限", example = "1")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:export')")
    public void exportDashboard(@RequestParam("reportCode") String reportCode,
                                @RequestParam(value = "showDataSet", required = false, defaultValue = "1") Integer showDataSet,
                                HttpServletResponse response) throws IOException {
        byte[] content = dashboardService.exportDashboard(reportCode, showDataSet);
        // 先设置响应头再写内容：内容超过响应缓冲区时会先提交响应，之后再设置的响应头不生效
        response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=" + HttpUtils.encodeUtf8(reportCode + ".zip"));
        response.setContentLength(content.length);
        IoUtil.write(response.getOutputStream(), false, content);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "导入 AJ 大屏", description = "覆盖指定报表的设计；带数据集定义时另需数据集新增权限，含脚本时还需脚本权限")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:import')")
    public CommonResult<Boolean> importDashboard(@RequestParam("reportCode") String reportCode,
                                                 @RequestParam("file") MultipartFile file) {
        dashboardService.importDashboard(reportCode, file);
        return success(true);
    }

}
