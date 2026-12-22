package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardGetDataReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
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
    @Resource
    private AjReportService reportService;

    @PostMapping("/create")
    @Operation(summary = "新增 AJ 大屏报表")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:create')")
    public CommonResult<Long> createDashboardReport(@Valid @RequestBody AjReportSaveReqVO createReqVO) {
        return success(reportService.createReport(createReqVO, AjReportTypeEnum.SCREEN_TYPES));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AJ 大屏报表", description = "基本信息、可见范围；必须带版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:update')")
    public CommonResult<Boolean> updateDashboardReport(@Valid @RequestBody AjReportSaveReqVO updateReqVO) {
        reportService.updateReport(updateReqVO, AjReportTypeEnum.SCREEN_TYPES);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 大屏报表", description = "逻辑删除，同时撤销它的全部分享；删除后同编码可以重新创建")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:delete')")
    public CommonResult<Boolean> deleteDashboardReport(@RequestParam("id") Long id) {
        reportService.deleteReport(id, AjReportTypeEnum.SCREEN_TYPES);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 大屏报表")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:delete')")
    public CommonResult<Boolean> deleteDashboardReportList(@RequestParam("ids") List<Long> ids) {
        reportService.deleteReportList(ids, AjReportTypeEnum.SCREEN_TYPES);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制 AJ 大屏报表", description = "基本信息、可见范围、设计内容一起复制；分享不复制")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:create')")
    public CommonResult<Long> copyDashboardReport(@Valid @RequestBody AjReportCopyReqVO copyReqVO) {
        return success(reportService.copyReport(copyReqVO, AjReportTypeEnum.SCREEN_TYPES));
    }

    @GetMapping("/get")
    @Operation(summary = "查询 AJ 大屏报表", description = "基本信息、可见范围；不含设计内容")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:update', 'report:aj:dashboard:design')")
    public CommonResult<AjReportRespVO> getDashboardReport(@RequestParam("id") Long id) {
        AjReportDO report = reportService.getReport(id, AjReportTypeEnum.SCREEN_TYPES);
        if (report == null) {
            return success(null);
        }
        reportService.validateReportReadable(report);
        return success(BeanUtils.toBean(report, AjReportRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AJ 大屏报表分页", description = "不按可见范围过滤；只含列表展示的字段")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<PageResult<AjReportRespVO>> getDashboardReportPage(@Validated AjReportPageReqVO pageReqVO) {
        PageResult<AjReportDO> pageResult = reportService.getReportPage(pageReqVO, AjReportTypeEnum.SCREEN_TYPES);
        return success(BeanUtils.toBean(pageResult, AjReportRespVO.class));
    }

    @GetMapping("/get-design")
    @Operation(summary = "查询 AJ 大屏的设计内容", description = "报表目录里没有该编码时，返回所有属性为空的对象；大屏尚未保存时 content 为空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "sales_screen")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<AjDashboardDesignRespVO> getDashboardDesign(@RequestParam("reportCode") String reportCode) {
        return success(dashboardService.getDashboardDesign(reportCode));
    }

    @PutMapping("/design")
    @Operation(summary = "保存 AJ 大屏的设计内容", description = "整组替换该报表的全部组件；带主表版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:dashboard:design')")
    public CommonResult<Integer> designDashboard(@Valid @RequestBody AjDashboardDesignReqVO reqVO) {
        return success(dashboardService.designDashboard(reqVO));
    }

    @PostMapping("/get-data")
    @Operation(summary = "查询 AJ 大屏单个图层的数据", description = "返回数据行数组（同源）")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<List<Map<String, Object>>> getChartData(@Valid @RequestBody AjDashboardGetDataReqVO reqVO) {
        return success(dashboardService.getChartDataList(reqVO));
    }

    @PostMapping("/get-data-page")
    @Operation(summary = "查询 AJ 大屏表格组件的数据分页",
            description = "只支持表格组件；contextData 带 pageNo、pageSize，返回当页数据行和真实总数，不补全时间轴")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:dashboard:query', 'report:aj:dashboard:design')")
    public CommonResult<PageResult<Map<String, Object>>> getChartDataPage(@Valid @RequestBody AjDashboardGetDataReqVO reqVO) {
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
        ServletUtils.writeAttachment(response, reportCode + ".zip", content);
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
