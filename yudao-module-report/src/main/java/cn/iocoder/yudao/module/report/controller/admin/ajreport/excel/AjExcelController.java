package cn.iocoder.yudao.module.report.controller.admin.ajreport.excel;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.service.ajreport.excel.AjExcelService;
import cn.iocoder.yudao.module.report.service.ajreport.excel.bo.AjExcelExportBO;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - AJ Excel 报表
 *
 * 迁移自 AJ-Report 的 ReportExcelController：详情、保存（新增与更新合并）、预览、导出（Excel、PDF）
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AJ Excel 报表")
@RestController
@RequestMapping("/report/aj/excel")
@Validated
public class AjExcelController {

    @Resource
    private AjExcelService excelService;
    @Resource
    private AjReportService reportService;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ Excel 报表内容", description = "还没保存过内容时返回空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "excel_demo")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj-excel:query', 'report:aj-excel:design')")
    public CommonResult<AjExcelRespVO> getExcel(@RequestParam("reportCode") String reportCode) {
        AjExcelDO excel = excelService.getExcel(reportCode);
        if (excel == null) {
            return success(null);
        }
        AjReportDO report = reportService.getReportByCode(reportCode);
        return success(BeanUtils.toBean(excel, AjExcelRespVO.class, respVO -> {
            if (report != null) {
                respVO.setReportName(report.getName()).setReportType(report.getType());
            }
        }));
    }

    @PostMapping("/save")
    @Operation(summary = "保存 AJ Excel 报表内容", description = "按 reportCode 新增或更新；带版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj-excel:design')")
    public CommonResult<Integer> saveExcel(@Valid @RequestBody AjExcelReqVO reqVO) {
        return success(excelService.saveExcel(reqVO));
    }

    @PostMapping("/preview")
    @Operation(summary = "预览 AJ Excel 报表", description = "服务端把数据集数据展开进表格")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj-excel:query', 'report:aj-excel:design')")
    public CommonResult<AjExcelRespVO> previewExcel(@Valid @RequestBody AjExcelReqVO reqVO) {
        return success(excelService.previewExcel(reqVO));
    }

    // TODO @AI：可以使用项目 的 export 一样的写法么？CANCEL：项目的 ExcelUtils.write 是把 VO 列表用 EasyExcel 写成表格，这里是已经生成好的 xlsx、PDF 字节；
    // ServletUtils.writeAttachment 先写内容再设响应头，文件超过响应缓冲区时响应头会丢，所以这里先设头再写
    @PostMapping("/export")
    @Operation(summary = "导出 AJ Excel 报表", description = "exportType：gaea_template_excel 导出 xlsx，gaea_template_pdf 导出 PDF")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj-excel:query', 'report:aj-excel:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportExcel(@Valid @RequestBody AjExcelReqVO reqVO, HttpServletResponse response) throws IOException {
        AjExcelExportBO file = excelService.exportExcel(reqVO);
        // 先设置响应头再写内容：内容较大时响应会先提交，之后再设置的头不生效
        response.setContentType(file.getContentType());
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(file.getFileName()));
        response.setContentLength(file.getContent().length);
        response.getOutputStream().write(file.getContent());
    }

}
