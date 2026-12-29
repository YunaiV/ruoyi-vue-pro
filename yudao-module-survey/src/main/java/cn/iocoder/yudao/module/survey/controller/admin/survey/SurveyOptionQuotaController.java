package cn.iocoder.yudao.module.survey.controller.admin.survey;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.*;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷名额")
@RestController
@RequestMapping("/survey/option-quota")
@Validated
public class SurveyOptionQuotaController {

    @Resource
    private SurveyOptionQuotaService optionQuotaService;

    @GetMapping("/list")
    @Operation(summary = "查询名额列表")
    @PreAuthorize("@ss.hasPermission('survey:survey:query')")
    public CommonResult<List<SurveyOptionQuotaRespVO>> getQuotaList(@Valid SurveyOptionQuotaListReqVO listReqVO) {
        return success(optionQuotaService.getQuotaList(listReqVO.getSurveyId(),
                listReqVO.getQuestionKey(), getLoginUserId()));
    }

    @PostMapping("/create-list")
    @Operation(summary = "批量新增名额")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> createQuotaList(@Valid @RequestBody SurveyOptionQuotaCreateListReqVO createReqVO) {
        optionQuotaService.createQuotaList(createReqVO, getLoginUserId());
        return success(true);
    }

    @PostMapping("/create-booking-list")
    @Operation(summary = "批量生成预约时段")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyOptionQuotaCreateBookingListRespVO> createBookingQuotaList(
            @Valid @RequestBody SurveyOptionQuotaCreateBookingListReqVO createReqVO) {
        return success(optionQuotaService.createBookingQuotaList(createReqVO, getLoginUserId()));
    }

    @PutMapping("/update-list")
    @Operation(summary = "批量更新名额", description = "上限小于已占用数的不更新，在结果中返回")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<SurveyOptionQuotaUpdateListRespVO> updateQuotaList(
            @Valid @RequestBody SurveyOptionQuotaUpdateListReqVO updateReqVO) {
        return success(optionQuotaService.updateQuotaList(updateReqVO, getLoginUserId()));
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除名额")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "ids", description = "名额编号列表", required = true, example = "1,2")
    })
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<Boolean> deleteQuotaList(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("ids") @NotEmpty(message = "名额编号列表不能为空")
            @Size(max = 500, message = "单次最多删除 500 个名额") List<Long> ids) {
        optionQuotaService.deleteQuotaList(surveyId, ids, getLoginUserId());
        return success(true);
    }

    @PostMapping("/reconcile")
    @Operation(summary = "校准名额已占用数")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:survey:update')")
    public CommonResult<List<SurveyOptionQuotaReconcileRespVO>> reconcileQuotaList(
            @RequestParam("surveyId") Long surveyId) {
        return success(optionQuotaService.reconcileQuotaList(surveyId, getLoginUserId()));
    }

}
