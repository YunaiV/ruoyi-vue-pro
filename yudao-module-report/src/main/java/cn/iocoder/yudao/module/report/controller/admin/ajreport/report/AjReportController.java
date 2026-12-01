package cn.iocoder.yudao.module.report.controller.admin.ajreport.report;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - AJ 报表目录
 *
 * 迁移自 AJ-Report 的报表管理
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AJ 报表")
@RestController
@RequestMapping("/report/aj/report")
@Validated
public class AjReportController {

    @Resource
    private AjReportService reportService;

    @PostMapping("/create")
    @Operation(summary = "创建 AJ 报表")
    @PreAuthorize("@ss.hasPermission('report:aj:report:create')")
    public CommonResult<Long> createReport(@Valid @RequestBody AjReportSaveReqVO createReqVO) {
        return success(reportService.createReport(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改 AJ 报表")
    @PreAuthorize("@ss.hasPermission('report:aj:report:update')")
    public CommonResult<Boolean> updateReport(@Valid @RequestBody AjReportSaveReqVO updateReqVO) {
        reportService.updateReport(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 报表", description = "报表逻辑删除，连带删除大屏、Excel 内容；分享同 AJ-Report 保留不动；删除后同编码可以重新创建")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:report:delete')")
    public CommonResult<Boolean> deleteReport(@RequestParam("id") Long id) {
        reportService.deleteReport(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 报表")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:report:delete')")
    public CommonResult<Boolean> deleteReportList(@RequestParam("ids") List<Long> ids) {
        reportService.deleteReportList(ids);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制 AJ 报表")
    @PreAuthorize("@ss.hasPermission('report:aj:report:copy')")
    public CommonResult<Long> copyReport(@Valid @RequestBody AjReportCopyReqVO copyReqVO) {
        return success(reportService.copyReport(copyReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得 AJ 报表")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:report:query')")
    public CommonResult<AjReportRespVO> getReport(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(reportService.getReport(id), AjReportRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得 AJ 报表分页", description = "报表、大屏、Excel、Word、PDF 五个菜单的查询权限任一即可")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:report:query', 'report:aj:dashboard:query', 'report:aj:excel:query', 'report:aj:word:query', 'report:aj:pdf:query')")
    public CommonResult<PageResult<AjReportRespVO>> getReportPage(@Valid AjReportPageReqVO pageReqVO) {
        return success(BeanUtils.toBean(reportService.getReportPage(pageReqVO), AjReportRespVO.class));
    }

}
