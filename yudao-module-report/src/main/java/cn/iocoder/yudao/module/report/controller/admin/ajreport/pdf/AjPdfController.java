package cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo.AjPdfSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.pdf.AjPdfDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjServletUtils;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.AjPdfService;
import cn.iocoder.yudao.module.report.service.ajreport.pdf.bo.AjPdfExportBO;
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

@Tag(name = "管理后台 - AJ PDF 报表")
@RestController
@RequestMapping("/report/aj/pdf")
@Validated
public class AjPdfController {

    @Resource
    private AjPdfService pdfService;
    @Resource
    private AjReportService reportService;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ PDF 报表内容",
            description = "还没保存过内容时只返回报表编号、编码、名称、类型；报表不存在或不是 PDF 类型时返回空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "pdf_demo")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:pdf:query', 'report:aj:pdf:design')")
    public CommonResult<AjPdfRespVO> getPdf(@RequestParam("reportCode") String reportCode) {
        AjReportDO report = reportService.getReportByCode(reportCode);
        if (report == null || ObjUtil.notEqual(AjReportTypeEnum.PDF.getType(), report.getType())) {
            return success(null);
        }
        AjPdfDO pdf = pdfService.getPdf(reportCode);
        if (pdf == null) {
            return success(buildUnsavedPdf(report));
        }
        return success(BeanUtils.toBean(pdf, AjPdfRespVO.class, respVO -> respVO.setReportId(report.getId())
                .setReportName(report.getName()).setReportType(report.getType())));
    }

    /**
     * 还没保存过内容时的详情，同 Word：只返回报表编号、编码、名称、类型，设计器据此按首次保存处理（带报表编号、不带版本号）
     *
     * @param report 报表，已校验是 PDF 类型
     * @return 只有基本信息的详情
     */
    private AjPdfRespVO buildUnsavedPdf(AjReportDO report) {
        return new AjPdfRespVO().setReportId(report.getId()).setReportCode(report.getCode())
                .setReportName(report.getName()).setReportType(report.getType());
    }

    @PostMapping("/save")
    @Operation(summary = "保存 AJ PDF 报表内容", description = "按 reportCode 新增或更新；带版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:pdf:design')")
    public CommonResult<Integer> savePdf(@Valid @RequestBody AjPdfSaveReqVO reqVO) {
        return success(pdfService.savePdf(reqVO));
    }

    @PostMapping("/preview")
    @Operation(summary = "预览 AJ PDF 报表", description = "服务端把数据集数据填进库里保存的快照，返回填好数据的快照与同次生成的 PDF（pdfData，base64）")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:pdf:query', 'report:aj:pdf:design')")
    public CommonResult<AjPdfRespVO> previewPdf(@Valid @RequestBody AjPdfPreviewReqVO reqVO) {
        return success(pdfService.previewPdf(reqVO));
    }

    @PostMapping("/import")
    @Operation(summary = "导入 PDF 为 AJ PDF 报表内容",
            description = "服务端用 PDFBox 读取文件，原 PDF 去掉活动内容后作为底图转成快照，并返回去掉、改动的内容；只做转换，不保存")
    @Parameter(name = "file", description = "PDF 文件", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:pdf:design')")
    public CommonResult<AjPdfImportRespVO> importPdf(@RequestParam("file") MultipartFile file) throws IOException {
        return success(pdfService.importPdf(file.getBytes(), file.getOriginalFilename()));
    }

    @PostMapping("/export")
    @Operation(summary = "导出 AJ PDF 报表", description = "返回 PDF 文件流，内容同预览；不支持的元素报错")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:pdf:query', 'report:aj:pdf:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportPdf(@Valid @RequestBody AjPdfPreviewReqVO reqVO, HttpServletResponse response) throws IOException {
        AjPdfExportBO file = pdfService.exportPdf(reqVO);
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

}
