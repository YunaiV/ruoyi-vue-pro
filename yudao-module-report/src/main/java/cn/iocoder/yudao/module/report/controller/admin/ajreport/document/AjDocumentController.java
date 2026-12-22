package cn.iocoder.yudao.module.report.controller.admin.ajreport.document;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentDesignRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo.AjDocumentPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportCopyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportPageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.service.ajreport.document.AjDocumentService;
import cn.iocoder.yudao.module.report.service.ajreport.document.bo.AjDocumentExportRespBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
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

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AJ 数据报表")
@RestController
@RequestMapping("/report/aj/document")
@Validated
public class AjDocumentController {

    @Resource
    private AjDocumentService documentService;

    // ========== 基本信息 ==========

    @PostMapping("/create")
    @Operation(summary = "新增 AJ 数据报表")
    @PreAuthorize("@ss.hasPermission('report:aj:document:create')")
    public CommonResult<Long> createDocument(@Valid @RequestBody AjReportSaveReqVO createReqVO) {
        return success(documentService.createDocument(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AJ 数据报表", description = "基本信息、可见范围；必须带版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:document:update')")
    public CommonResult<Boolean> updateDocument(@Valid @RequestBody AjReportSaveReqVO updateReqVO) {
        documentService.updateDocument(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 数据报表", description = "逻辑删除，同时撤销它的全部分享；删除后同编码可以重新创建")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:document:delete')")
    public CommonResult<Boolean> deleteDocument(@RequestParam("id") Long id) {
        documentService.deleteDocument(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 数据报表")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:document:delete')")
    public CommonResult<Boolean> deleteDocumentList(@RequestParam("ids") List<Long> ids) {
        documentService.deleteDocumentList(ids);
        return success(true);
    }

    @PostMapping("/copy")
    @Operation(summary = "复制 AJ 数据报表", description = "基本信息、可见范围、设计内容一起复制；分享不复制")
    @PreAuthorize("@ss.hasPermission('report:aj:document:create')")
    public CommonResult<Long> copyDocument(@Valid @RequestBody AjReportCopyReqVO copyReqVO) {
        return success(documentService.copyDocument(copyReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "查询 AJ 数据报表", description = "基本信息、可见范围；不含设计内容")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:update', 'report:aj:document:design')")
    public CommonResult<AjReportRespVO> getDocument(@RequestParam("id") Long id) {
        return success(documentService.getDocument(id));
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AJ 数据报表分页", description = "不按可见范围过滤；只含列表展示的字段")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:design')")
    public CommonResult<PageResult<AjReportRespVO>> getDocumentPage(@Validated AjReportPageReqVO pageReqVO) {
        return success(documentService.getDocumentPage(pageReqVO));
    }

    @GetMapping("/get-design")
    @Operation(summary = "查询 AJ 数据报表的设计内容",
            description = "始终带报表编号、类型和版本号；还没保存过内容时只返回报表编号、编码、名称、类型、版本号；报表不存在或不是数据报表时返回空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "excel_demo")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:design')")
    public CommonResult<AjDocumentDesignRespVO> getDocumentDesign(@RequestParam("reportCode") String reportCode) {
        return success(documentService.getDocumentDesign(reportCode));
    }

    @PutMapping("/design")
    @Operation(summary = "保存 AJ 数据报表的设计内容",
            description = "带报表编号和版本号，版本号与库里不一致时拒绝；内容按库里报表的类型校验；返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:document:design')")
    public CommonResult<Integer> designDocument(@Valid @RequestBody AjDocumentDesignReqVO reqVO) {
        return success(documentService.designDocument(reqVO));
    }

    @PostMapping("/preview")
    @Operation(summary = "预览 AJ 数据报表",
            description = "服务端把数据集数据填进库里保存的内容，返回填好数据的快照；PDF 报表由浏览器按快照生成 PDF")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:design')")
    public CommonResult<AjDocumentDesignRespVO> previewDocument(@Valid @RequestBody AjDocumentPreviewReqVO reqVO) {
        return success(documentService.previewDocument(reqVO));
    }

    @PostMapping("/import")
    @Operation(summary = "导入文件为 AJ 数据报表的设计内容",
            description = "服务端把 xlsx、docx、PDF 文件转成对应类型的快照返回，并返回不保留、降级、去掉的内容；只做转换，不保存")
    @Parameters({
            @Parameter(name = "type", description = "要转成哪种报表的内容：excel、word、pdf", required = true, example = "excel"),
            @Parameter(name = "file", description = "文件：excel 传 xlsx，word 传 docx，pdf 传 PDF", required = true)
    })
    @PreAuthorize("@ss.hasPermission('report:aj:document:design')")
    public CommonResult<AjDocumentImportRespVO> importDocument(@RequestParam("type") String type,
                                                               @RequestParam("file") MultipartFile file) throws IOException {
        return success(documentService.importDocument(type, file.getBytes(), file.getOriginalFilename()));
    }

    @PostMapping("/export")
    @Operation(summary = "导出 AJ 数据报表",
            description = "返回文件流，内容同预览。Excel 报表按 exportType 导出 xlsx、PDF、Word（docx）；Word 报表导出 docx，PDF 报表导出 PDF")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportDocument(@Valid @RequestBody AjDocumentPreviewReqVO reqVO, HttpServletResponse response) throws IOException {
        AjDocumentExportRespBO file = documentService.exportDocument(reqVO);
        ServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @PostMapping("/print")
    @Operation(summary = "打印 AJ 数据报表", description = "返回 PDF 文件流（inline），内容同预览；权限、取数同导出。目前只有 Word 报表支持")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:document:query', 'report:aj:document:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void printDocument(@Valid @RequestBody AjDocumentPreviewReqVO reqVO, HttpServletResponse response) throws IOException {
        AjDocumentExportRespBO file = documentService.printDocument(reqVO);
        ServletUtils.writeInline(response, file.getFileName(), file.getContentType(), file.getContent());
    }

}
