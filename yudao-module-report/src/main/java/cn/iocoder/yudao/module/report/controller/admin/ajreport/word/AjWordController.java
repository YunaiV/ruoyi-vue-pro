package cn.iocoder.yudao.module.report.controller.admin.ajreport.word;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordImportRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordPreviewReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo.AjWordSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.word.AjWordDO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.core.util.AjServletUtils;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import cn.iocoder.yudao.module.report.service.ajreport.word.AjWordService;
import cn.iocoder.yudao.module.report.service.ajreport.word.bo.AjWordExportBO;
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

@Tag(name = "管理后台 - AJ Word 报表")
@RestController
@RequestMapping("/report/aj/word")
@Validated
public class AjWordController {

    @Resource
    private AjWordService wordService;
    @Resource
    private AjReportService reportService;

    @GetMapping("/get")
    @Operation(summary = "获得 AJ Word 报表内容",
            description = "还没保存过内容时只返回报表编号、编码、名称、类型；报表不存在或不是 Word 类型时返回空")
    @Parameter(name = "reportCode", description = "报表编码", required = true, example = "word_demo")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:word:query', 'report:aj:word:design')")
    public CommonResult<AjWordRespVO> getWord(@RequestParam("reportCode") String reportCode) {
        AjReportDO report = reportService.getReportByCode(reportCode);
        if (report == null || ObjUtil.notEqual(AjReportTypeEnum.WORD.getType(), report.getType())) {
            return success(null);
        }
        AjWordDO word = wordService.getWord(reportCode);
        if (word == null) {
            return success(buildUnsavedWord(report));
        }
        return success(BeanUtils.toBean(word, AjWordRespVO.class, respVO -> respVO.setReportId(report.getId())
                .setReportName(report.getName()).setReportType(report.getType())));
    }

    /**
     * 还没保存过内容时的详情：只返回报表编号、编码、名称、类型，content、setCodes、setParam、version 等保持为空，
     * 设计器据此按首次保存处理（带报表编号、不带版本号）
     *
     * @param report 报表，已校验是 Word 类型
     * @return 只有基本信息的详情
     */
    private AjWordRespVO buildUnsavedWord(AjReportDO report) {
        return new AjWordRespVO().setReportId(report.getId()).setReportCode(report.getCode())
                .setReportName(report.getName()).setReportType(report.getType());
    }

    @PostMapping("/save")
    @Operation(summary = "保存 AJ Word 报表内容", description = "按 reportCode 新增或更新；带版本号做乐观锁，返回保存后的版本号")
    @PreAuthorize("@ss.hasPermission('report:aj:word:design')")
    public CommonResult<Integer> saveWord(@Valid @RequestBody AjWordSaveReqVO reqVO) {
        return success(wordService.saveWord(reqVO));
    }

    @PostMapping("/preview")
    @Operation(summary = "预览 AJ Word 报表", description = "服务端把数据集数据填进库里保存的文档，返回填好数据的 Univer 文档快照；导出用同一份快照")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:word:query', 'report:aj:word:design')")
    public CommonResult<AjWordRespVO> previewWord(@Valid @RequestBody AjWordPreviewReqVO reqVO) {
        return success(wordService.previewWord(reqVO));
    }

    @PostMapping("/import")
    @Operation(summary = "导入 docx 为 AJ Word 报表内容",
            description = "服务端用 POI 读取文件，转成 Univer 文档快照的 JSON 字符串，并返回不保留、降级的元素；只做转换，不保存")
    @Parameter(name = "file", description = "docx 文件", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:word:design')")
    public CommonResult<AjWordImportRespVO> importWord(@RequestParam("file") MultipartFile file) throws IOException {
        return success(wordService.importWord(file.getBytes(), file.getOriginalFilename()));
    }

    @PostMapping("/export")
    @Operation(summary = "导出 AJ Word 报表", description = "返回 docx 文件流，内容同预览")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:word:query', 'report:aj:word:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportWord(@Valid @RequestBody AjWordPreviewReqVO reqVO, HttpServletResponse response) throws IOException {
        AjWordExportBO file = wordService.exportWord(reqVO);
        AjServletUtils.writeAttachment(response, file.getFileName(), file.getContentType(), file.getContent());
    }

    @PostMapping("/print")
    @Operation(summary = "打印 AJ Word 报表", description = "返回 PDF 文件流（inline），内容同预览；权限、取数同导出")
    @PreAuthorize("@ss.hasAnyPermissions('report:aj:word:query', 'report:aj:word:design')")
    @ApiAccessLog(operateType = EXPORT)
    public void printWord(@Valid @RequestBody AjWordPreviewReqVO reqVO, HttpServletResponse response) throws IOException {
        AjWordExportBO file = wordService.printWord(reqVO);
        AjServletUtils.writeInline(response, file.getFileName(), file.getContentType(), file.getContent());
    }

}
