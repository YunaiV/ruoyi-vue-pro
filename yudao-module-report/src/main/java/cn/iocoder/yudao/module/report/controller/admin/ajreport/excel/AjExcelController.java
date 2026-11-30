package cn.iocoder.yudao.module.report.controller.admin.ajreport.excel;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo.AjExcelRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.excel.AjExcelDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjServletUtils;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - AJ Excel 报表
 *
 * 迁移自 AJ-Report 的 ReportExcelController：详情、保存（新增与更新合并）、预览、导出（Excel、PDF）；
 * 芋道新增导入 xlsx（服务端用 POI 转成 Univer 工作簿快照，不落库，上游跟进 AF.24）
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
    @Operation(summary = "获得 AJ Excel 报表内容",
            description = "还没保存过内容时只返回报表编码、名称、类型；报表不存在或不是 Excel 类型时返回空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "excel_demo")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:excel:query', 'report:aj:excel:design')")
    public CommonResult<AjExcelRespVO> getExcel(@RequestParam("reportCode") String reportCode) {
        AjExcelDO excel = excelService.getExcel(reportCode);
        if (excel == null) {
            return success(buildUnsavedExcel(reportCode));
        }
        AjReportDO report = reportService.getReportByCode(reportCode);
        return success(BeanUtils.toBean(excel, AjExcelRespVO.class, respVO -> {
            if (report != null) {
                respVO.setReportName(report.getName()).setReportType(report.getType());
            }
        }));
    }

    /**
     * 还没保存过内容时的详情：当前租户的报表目录里存在、且是 Excel 类型的报表，只返回报表编码、名称、类型，
     * 供刚新建的报表首次打开设计器、查看器时显示报表名称；content、setCodes、setParam、version 等保持为空，
     * 设计器据此按首次保存处理（不带版本号）
     *
     * @param reportCode 报表编码
     * @return 只有基本信息的详情；报表不存在或不是 Excel 类型时为 null，同原来还没保存过内容时的返回
     */
    private AjExcelRespVO buildUnsavedExcel(String reportCode) {
        AjReportDO report = reportService.getReportByCode(reportCode);
        if (report == null || ObjUtil.notEqual(AjReportTypeEnum.EXCEL.getType(), report.getType())) {
            return null;
        }
        return new AjExcelRespVO().setReportCode(report.getCode()).setReportName(report.getName())
                .setReportType(report.getType());
    }

    @PostMapping("/save")
    @Operation(summary = "保存 AJ Excel 报表内容", description = "按 reportCode 新增或更新；带版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:excel:design')")
    public CommonResult<Integer> saveExcel(@Valid @RequestBody AjExcelReqVO reqVO) {
        return success(excelService.saveExcel(reqVO));
    }

    @PostMapping("/preview")
    @Operation(summary = "预览 AJ Excel 报表", description = "服务端把数据集数据展开进表格")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:excel:query', 'report:aj:excel:design')")
    public CommonResult<AjExcelRespVO> previewExcel(@Valid @RequestBody AjExcelReqVO reqVO) {
        return success(excelService.previewExcel(reqVO));
    }

    @PostMapping("/import")
    @Operation(summary = "导入 xlsx 为 AJ Excel 报表内容", description = "服务端用 POI 读取文件，转成 Univer 工作簿快照的 JSON 字符串返回；只做转换，不保存")
    @Parameter(name = "file", description = "xlsx 文件", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:excel:design')")
    public CommonResult<String> importExcel(@RequestParam("file") MultipartFile file) throws IOException {
        return success(excelService.importExcel(file.getBytes()));
    }

    @PostMapping("/export")
    @Operation(summary = "导出 AJ Excel 报表", description = "exportType：gaea_template_excel 导出 xlsx，gaea_template_pdf 导出 PDF，gaea_template_word 导出 Word（docx）")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:excel:query', 'report:aj:excel:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportExcel(@Valid @RequestBody AjExcelReqVO reqVO, HttpServletResponse response) throws IOException {
        AjExcelExportBO file = excelService.exportExcel(reqVO);
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

}
