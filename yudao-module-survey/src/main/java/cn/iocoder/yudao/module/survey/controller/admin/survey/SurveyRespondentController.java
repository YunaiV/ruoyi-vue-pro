package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.framework.idempotent.core.keyresolver.impl.UserIdempotentKeyResolver;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent.*;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyRespondentSheetRespBO;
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
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷受访者")
@RestController
@RequestMapping("/survey/respondent")
@Validated
public class SurveyRespondentController {

    @Resource
    private SurveyRespondentService respondentService;

    @GetMapping("/page")
    @Operation(summary = "查询填报对象分页")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<PageResult<SurveyRespondentRespVO>> getRespondentPage(
            @Valid SurveyRespondentPageReqVO pageReqVO) {
        return success(respondentService.getRespondentPage(pageReqVO, getLoginUserId()));
    }

    @PostMapping("/create-user-list")
    @Operation(summary = "批量添加内部员工")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Integer> createUserRespondentList(
            @Valid @RequestBody SurveyRespondentCreateUserListReqVO createReqVO) {
        return success(respondentService.createUserRespondentList(createReqVO, getLoginUserId()));
    }

    @PostMapping("/create-external")
    @Operation(summary = "新增外部填报对象")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Long> createExternalRespondent(
            @Valid @RequestBody SurveyRespondentExternalSaveReqVO createReqVO) {
        return success(respondentService.createExternalRespondent(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-external")
    @Operation(summary = "更新外部填报对象")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> updateExternalRespondent(
            @Valid @RequestBody SurveyRespondentExternalSaveReqVO updateReqVO) {
        respondentService.updateExternalRespondent(updateReqVO, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量移除填报对象")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "ids", description = "编号列表", required = true, example = "1,2")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> deleteRespondentList(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("ids") @NotEmpty(message = "编号列表不能为空")
            @Size(max = 500, message = "单次最多移除 500 个填报对象") List<Long> ids) {
        respondentService.deleteRespondentList(surveyId, ids, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "查询外部白名单导入模板")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public void importTemplate(@RequestParam("surveyId") Long surveyId, HttpServletResponse response) throws IOException {
        SurveyRespondentSheetRespBO sheet = respondentService.getImportTemplate(surveyId, getLoginUserId());
        ExcelUtils.write(response, "外部白名单导入模板.xls", "外部白名单", sheet.getHeads(), sheet.getRows());
    }

    @PostMapping("/import")
    @Operation(summary = "导入外部白名单")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "updateSupport", description = "是否更新已存在的对象", example = "false"),
            @Parameter(name = "file", description = "Excel 文件", required = true)
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyRespondentImportRespVO> importExcel(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam(value = "updateSupport", required = false, defaultValue = "false") Boolean updateSupport,
            @RequestParam("file") MultipartFile file) {
        return success(respondentService.importRespondentList(surveyId, updateSupport, file, getLoginUserId()));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出填报对象 Excel")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportRespondentExcel(@Valid SurveyRespondentPageReqVO reqVO,
                                      HttpServletResponse response) throws IOException {
        SurveyRespondentSheetRespBO sheet = respondentService.getExportSheet(reqVO, getLoginUserId());
        ExcelUtils.write(response, "填报对象.xls", "填报对象", sheet.getHeads(), sheet.getRows());
    }

    @GetMapping("/get-unfilled-count")
    @Operation(summary = "查询内部问卷的未填人数")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<SurveyRespondentUnfilledCountRespVO> getUnfilledCount(@RequestParam("surveyId") Long surveyId) {
        return success(respondentService.getUnfilledCount(surveyId, getLoginUserId()));
    }

    @PostMapping("/remind-unfilled")
    @Operation(summary = "催填未填的员工")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    @Idempotent(timeout = 10, keyResolver = UserIdempotentKeyResolver.class, message = "正在催填，请勿重复提交")
    public CommonResult<SurveyMailSubmitRespVO> remindUnfilled(@Valid @RequestBody SurveyRespondentRemindReqVO reqVO) {
        return success(respondentService.remindUnfilled(reqVO, getLoginUserId()));
    }

    @PostMapping("/send-mail-invite")
    @Operation(summary = "发送邮件邀请")
    @PreAuthorize("@ss.hasPermission('survey:mail-invite:send')")
    @Idempotent(timeout = 10, keyResolver = UserIdempotentKeyResolver.class, message = "正在发送，请勿重复提交")
    public CommonResult<SurveyMailSubmitRespVO> sendMailInvite(@Valid @RequestBody SurveyMailInviteSendReqVO sendReqVO) {
        return success(respondentService.sendMailInvite(sendReqVO, getLoginUserId()));
    }

}
