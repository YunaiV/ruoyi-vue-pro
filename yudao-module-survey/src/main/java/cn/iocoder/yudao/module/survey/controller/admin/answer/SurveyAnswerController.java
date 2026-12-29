package cn.iocoder.yudao.module.survey.controller.admin.answer;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.*;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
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

    @PutMapping("/update-status")
    @Operation(summary = "作废或恢复答卷")
    @PreAuthorize("@ss.hasPermission('survey:answer:update')")
    public CommonResult<SurveyAnswerUpdateStatusRespVO> updateAnswerStatus(
            @Valid @RequestBody SurveyAnswerUpdateStatusReqVO updateReqVO) {
        return success(answerUpdateService.updateAnswerStatusList(updateReqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除答卷")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:delete')")
    public CommonResult<Boolean> deleteAnswer(@RequestParam("id") Long id) {
        answerUpdateService.deleteAnswer(id, getLoginUserId());
        return success(true);
    }

    // TODO DONE @AI：这个全局是不是有枚举哦？拿过去？；已新增 ContentTypeEnum.XLSX / ZIP 并替换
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
        SurveyExportFileRespBO exportFile = answerQueryService.exportAnswerAttachment(surveyId, ids, getLoginUserId());
        ServletUtils.writeAttachment(response, exportFile.getFilename(), ContentTypeEnum.ZIP.getType(),
                exportFile.getFile(), true);
    }

}
