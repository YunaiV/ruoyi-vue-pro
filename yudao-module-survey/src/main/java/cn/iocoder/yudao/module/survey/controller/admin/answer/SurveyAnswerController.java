package cn.iocoder.yudao.module.survey.controller.admin.answer;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.*;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerExportFormatEnum;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportExcelRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.IMPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷答卷")
@RestController
@RequestMapping("/survey/answer")
@Validated
public class SurveyAnswerController {

    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    private SurveyAnswerUpdateService answerUpdateService;

    @GetMapping("/page")
    @Operation(summary = "查询答卷分页")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<PageResult<SurveyAnswerRespVO>> getAnswerPage(@Valid SurveyAnswerPageReqVO pageReqVO) {
        return success(answerQueryService.getAnswerPage(pageReqVO, getLoginUserId()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<SurveyAnswerDetailRespVO> getAnswer(@RequestParam("id") Long id) {
        return success(answerQueryService.getAnswer(id, getLoginUserId()));
    }

    @GetMapping("/list-by-ids")
    @Operation(summary = "查询答卷详情列表", description = "用于批量打印")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "ids", description = "答卷编号列表", required = true, example = "1,2")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyAnswerDetailRespVO>> getAnswerListByIds(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("ids") @Size(max = 100, message = "单次最多查询 100 份答卷") List<Long> ids) {
        return success(answerQueryService.getAnswerDetailList(surveyId, ids, getLoginUserId()));
    }

    @GetMapping("/column-list")
    @Operation(summary = "查询答卷列表的题目列", description = "覆盖历史版本已删除的题目")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyAnswerColumnRespVO>> getAnswerColumnList(
            @RequestParam("surveyId") Long surveyId) {
        return success(answerQueryService.getAnswerColumnList(surveyId, getLoginUserId()));
    }

    @PostMapping("/create")
    @Operation(summary = "补录答卷", description = "按当前线上版本校验，不限制收集状态与填写次数")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<Long> createAnswer(@Valid @RequestBody SurveyAnswerCreateReqVO createReqVO) {
        return success(answerUpdateService.createAnswer(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "编辑答卷", description = "只支持有效答卷，按答卷所属版本校验")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<Boolean> updateAnswer(@Valid @RequestBody SurveyAnswerUpdateReqVO updateReqVO) {
        answerUpdateService.updateAnswer(updateReqVO, getLoginUserId());
        return success(true);
    }

    @PostMapping("/upload")
    @Operation(summary = "上传答卷附件", description = "用于补录、编辑答卷时的附件与签名题")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyUploadRespVO> uploadAnswerFile(@Valid SurveyAnswerUploadReqVO uploadReqVO) {
        return success(answerUpdateService.uploadFile(uploadReqVO, getLoginUserId()));
    }

    @PostMapping("/ocr-recognize")
    @Operation(summary = "识别图片并返回可回填的字段", description = "用于补录、编辑答卷；只支持已开启 OCR 识图填表的题目")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyOcrRecognizeRespVO> recognizeOcr(@Valid SurveyAnswerOcrRecognizeReqVO reqVO) {
        return success(answerUpdateService.recognizeOcr(reqVO, getLoginUserId()));
    }

    @GetMapping("/import-template")
    @Operation(summary = "下载答卷导入模板", description = "按当前线上版本中支持导入的题目生成")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public void importTemplate(@RequestParam("surveyId") Long surveyId, HttpServletResponse response) throws IOException {
        SurveyExportExcelRespBO excel = answerUpdateService.getImportTemplate(surveyId, getLoginUserId());
        ExcelUtils.write(response, excel.getFilename(), "答卷", excel.getHeads(), excel.getRows());
    }

    @PostMapping("/import")
    @Operation(summary = "导入答卷", description = "单次最多 500 行，单行失败不影响其它行")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "file", description = "Excel 文件", required = true)
    })
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    @ApiAccessLog(operateType = IMPORT)
    public CommonResult<SurveyAnswerImportRespVO> importExcel(@RequestParam("surveyId") Long surveyId,
                                                               @RequestParam("file") MultipartFile file) {
        return success(answerUpdateService.importAnswerList(surveyId, file, getLoginUserId()));
    }

    @PutMapping("/update-status")
    @Operation(summary = "作废或恢复答卷")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyAnswerUpdateStatusRespVO> updateAnswerStatus(
            @Valid @RequestBody SurveyAnswerUpdateStatusReqVO updateReqVO) {
        return success(answerUpdateService.updateAnswerStatusList(updateReqVO, getLoginUserId()));
    }

    @PutMapping("/audit")
    @Operation(summary = "审核答卷", description = "只能审核有效答卷，不影响统计与名额")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyAnswerBatchRespVO> auditAnswer(@Valid @RequestBody SurveyAnswerAuditReqVO auditReqVO) {
        return success(answerUpdateService.auditAnswerList(auditReqVO, getLoginUserId()));
    }

    @PostMapping("/check-in")
    @Operation(summary = "核销答卷", description = "按核销码或答卷编号核销")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyAnswerCheckInRespVO> checkInAnswer(@Valid @RequestBody SurveyAnswerCheckInReqVO checkInReqVO) {
        return success(answerUpdateService.checkInAnswer(checkInReqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除答卷", description = "移入回收站")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<Boolean> deleteAnswer(@RequestParam("id") Long id) {
        answerUpdateService.deleteAnswer(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/recycle-page")
    @Operation(summary = "查询回收站答卷分页")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<PageResult<SurveyAnswerRecycleRespVO>> getAnswerRecyclePage(
            @Valid SurveyAnswerRecyclePageReqVO pageReqVO) {
        return success(answerQueryService.getAnswerRecyclePage(pageReqVO, getLoginUserId()));
    }

    @PutMapping("/restore")
    @Operation(summary = "从回收站恢复答卷")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<Boolean> restoreAnswer(@RequestParam("id") Long id) {
        answerUpdateService.restoreRecycledAnswer(id, getLoginUserId());
        return success(true);
    }

    @PutMapping("/restore-list")
    @Operation(summary = "从回收站批量恢复答卷", description = "单份失败不影响其它")
    @Parameter(name = "ids", description = "答卷编号列表", required = true, example = "1024,2048")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<SurveyAnswerBatchRespVO> restoreAnswerList(
            @RequestParam("ids") @NotEmpty(message = "答卷编号列表不能为空")
            @Size(max = 100, message = "单次最多恢复 100 份答卷") List<Long> ids) {
        return success(answerUpdateService.restoreRecycledAnswerList(ids, getLoginUserId()));
    }

    @DeleteMapping("/purge")
    @Operation(summary = "彻底删除回收站中的答卷")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<Boolean> purgeAnswer(@RequestParam("id") Long id) {
        answerUpdateService.purgeRecycledAnswer(id, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/purge-list")
    @Operation(summary = "批量彻底删除回收站中的答卷", description = "单份失败不影响其它")
    @Parameter(name = "ids", description = "答卷编号列表", required = true, example = "1024,2048")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<SurveyAnswerBatchRespVO> purgeAnswerList(
            @RequestParam("ids") @NotEmpty(message = "答卷编号列表不能为空")
            @Size(max = 100, message = "单次最多彻底删除 100 份答卷") List<Long> ids) {
        return success(answerUpdateService.purgeRecycledAnswerList(ids, getLoginUserId()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出答卷 Excel")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswerExcel(@Valid SurveyAnswerExportReqVO reqVO,
                                  HttpServletResponse response) throws IOException {
        SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerExcel(reqVO, getLoginUserId());
        ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.XLSX.getType(),
                exportFile.getFile(), true);
    }

    @PostMapping("/export")
    @Operation(summary = "导出答卷", description = "支持 Excel、CSV、Excel + 附件压缩包、SPSS；勾选的答卷与导出列较多，使用 POST 避免 URL 超长")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswer(@Valid @RequestBody SurveyAnswerExportReqVO reqVO,
                             HttpServletResponse response) throws IOException {
        if (SurveyAnswerExportFormatEnum.CSV.getFormat().equals(reqVO.getFormat())) {
            SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerCsv(reqVO, getLoginUserId());
            ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.CSV.getType(),
                    exportFile.getFile(), true);
        } else if (SurveyAnswerExportFormatEnum.ZIP.getFormat().equals(reqVO.getFormat())) {
            SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerBundle(reqVO, getLoginUserId());
            ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.ZIP.getType(),
                    exportFile.getFile(), true);
        } else if (SurveyAnswerExportFormatEnum.SPSS.getFormat().equals(reqVO.getFormat())) {
            SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerSpss(reqVO, getLoginUserId());
            ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.ZIP.getType(),
                    exportFile.getFile(), true);
        } else {
            exportAnswerExcel(reqVO, response);
        }
    }

    @PostMapping("/export-word")
    @Operation(summary = "按 Word 模板套打答卷", description = "一份时返回 .docx 文件，多份时返回 ZIP 压缩包")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswerWord(@Valid @RequestBody SurveyAnswerWordExportReqVO reqVO,
                                 HttpServletResponse response) throws IOException {
        SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerWord(reqVO, getLoginUserId());
        ContentTypeEnum contentType = exportFile.getFilename().endsWith(".docx") ? ContentTypeEnum.DOCX : ContentTypeEnum.ZIP;
        ServletUtils.writeAttachment(response, exportFile.getFilename(), contentType.getType(),
                exportFile.getFile(), true);
    }

    @GetMapping("/export-attachment")
    @Operation(summary = "导出答卷附件 ZIP")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "ids", description = "答卷编号列表，为空时导出全部有效答卷", example = "1,2")
    @Parameter(name = "attachmentNameTemplate", description = "附件命名模板，为空时使用默认命名",
            example = "{serialNo}/{questionTitle}_{sourceName}")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswerAttachment(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam(value = "ids", required = false) List<Long> ids,
            @RequestParam(value = "attachmentNameTemplate", required = false)
            @Size(max = 120, message = "附件命名模板不能超过 120 个字符") String attachmentNameTemplate,
            HttpServletResponse response) throws IOException {
        SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerAttachment(
                surveyId, ids, attachmentNameTemplate, getLoginUserId());
        ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.ZIP.getType(),
                exportFile.getFile(), true);
    }

}
