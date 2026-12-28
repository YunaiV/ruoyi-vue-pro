package cn.iocoder.yudao.module.survey.controller.admin.answer;

import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.*;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportFileRespBO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 问卷答卷")
@RestController
@RequestMapping("/survey/answer")
@Validated
public class SurveyAnswerController {

    /**
     * Excel（xlsx）文件的响应类型
     */
    // TODO @AI：这个全局是不是有枚举哦？拿过去？
    private static final String CONTENT_TYPE_EXCEL =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    /**
     * ZIP 压缩包的响应类型
     */
    // TODO @AI：这个全局是不是有枚举哦？拿过去？
    private static final String CONTENT_TYPE_ZIP = "application/zip";

    @Resource
    private SurveyAnswerService answerService;

    @GetMapping("/page")
    @Operation(summary = "查询答卷分页")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<PageResult<SurveyAnswerRespVO>> getAnswerPage(@Valid SurveyAnswerPageReqVO pageReqVO) {
        return success(answerService.getAnswerPage(pageReqVO, getLoginUserId()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<SurveyAnswerDetailRespVO> getAnswer(@RequestParam("id") Long id) {
        return success(answerService.getAnswer(id, getLoginUserId()));
    }

    @GetMapping("/list-by-ids")
    @Operation(summary = "查询答卷详情列表", description = "用于批量打印")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "ids", description = "答卷编号列表", required = true, example = "1,2")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyAnswerDetailRespVO>> getAnswerListByIds(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("ids") @Size(max = 100, message = "单次最多查询 100 份答卷") List<Long> ids) {
        return success(answerService.getAnswerDetailList(surveyId, ids, getLoginUserId()));
    }

    @GetMapping("/column-list")
    @Operation(summary = "查询答卷列表的题目列", description = "覆盖历史版本已删除的题目")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyAnswerColumnRespVO>> getAnswerColumnList(
            @RequestParam("surveyId") Long surveyId) {
        return success(answerService.getAnswerColumnList(surveyId, getLoginUserId()));
    }

    @PutMapping("/update-status")
    @Operation(summary = "作废或恢复答卷")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyAnswerUpdateStatusRespVO> updateAnswerStatus(
            @Valid @RequestBody SurveyAnswerUpdateStatusReqVO updateReqVO) {
        return success(answerService.updateAnswerStatusList(updateReqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除答卷")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<Boolean> deleteAnswer(@RequestParam("id") Long id) {
        answerService.deleteAnswer(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出答卷 Excel")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswerExcel(@Valid SurveyAnswerExportReqVO reqVO,
                                  HttpServletResponse response) throws IOException {
        writeFile(response, answerService.exportAnswerExcel(reqVO, getLoginUserId()), CONTENT_TYPE_EXCEL);
    }

    @GetMapping("/export-attachment")
    @Operation(summary = "导出答卷附件 ZIP")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "ids", description = "答卷编号列表，为空时导出全部有效答卷", example = "1,2")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAnswerAttachment(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam(value = "ids", required = false)
            @Size(max = 500, message = "单次最多导出 500 份答卷的附件") List<Long> ids,
            HttpServletResponse response) throws IOException {
        writeFile(response, answerService.exportAnswerAttachment(surveyId, ids, getLoginUserId()),
                CONTENT_TYPE_ZIP);
    }

    //  TODO @AI：是不是弄到 excelutils 或者哪里？这样复用性更好呀。
    /**
     * 输出导出文件，无论下载是否中断都删除临时文件
     */
    private static void writeFile(HttpServletResponse response, SurveyExportFileRespBO exportFile,
                                  String contentType) throws IOException {
        try {
            response.setContentLengthLong(exportFile.getFile().length());
            FileUtil.writeToStream(exportFile.getFile(), ServletUtils.getAttachmentOutputStream(
                    response, exportFile.getFilename(), contentType));
        } finally {
            FileUtil.del(exportFile.getFile());
        }
    }

}
