package cn.iocoder.yudao.module.survey.controller.admin.statistics;

import cn.hutool.core.io.file.FileNameUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsCrossReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsExportWordReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷统计")
@RestController
@RequestMapping("/survey/statistics")
@Validated
public class SurveyStatisticsController {

    @Resource
    private SurveyStatisticsService statisticsService;
    @Resource
    private SurveyService surveyService;

    @GetMapping("/overview")
    @Operation(summary = "查询数据概览")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<SurveyStatisticsOverviewRespVO> getOverview(@RequestParam("surveyId") Long surveyId) {
        return success(statisticsService.getOverview(surveyId, getLoginUserId()));
    }

    @GetMapping("/trend")
    @Operation(summary = "查询回收趋势")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyStatisticsTrendRespVO>> getTrendList(@Valid SurveyStatisticsTrendReqVO reqVO) {
        return success(statisticsService.getTrendList(reqVO, getLoginUserId()));
    }

    @GetMapping("/question-list")
    @Operation(summary = "查询分题统计")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "questionKeys", description = "题目 Key 列表", required = true, example = "q_1,q_2")
    @Parameter(name = "channelCode", description = "渠道码，不传时不限；匿名问卷忽略该条件", example = "default")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyQuestionStatRespVO>> getQuestionStatList(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("questionKeys") @NotEmpty(message = "题目不能为空")
            @Size(max = 10, message = "单次最多统计 10 道题") List<String> questionKeys,
            @RequestParam(value = "channelCode", required = false) String channelCode) {
        return success(statisticsService.getQuestionStatList(surveyId, questionKeys, channelCode, getLoginUserId()));
    }

    @GetMapping("/text-list")
    @Operation(summary = "查询题目最近的作答内容", description = "最多 20 条")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @Parameter(name = "questionKey", description = "题目 Key", required = true, example = "q_1")
    @Parameter(name = "columnKey", description = "填空项、列或子题 Key", example = "q_1_b1")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<List<SurveyTextStatRespVO>> getTextStatList(
            @RequestParam("surveyId") Long surveyId,
            @RequestParam("questionKey") String questionKey,
            @RequestParam(value = "columnKey", required = false) String columnKey) {
        return success(statisticsService.getTextStatList(surveyId, questionKey, columnKey, getLoginUserId()));
    }

    @GetMapping("/cross")
    @Operation(summary = "查询交叉分析")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<SurveyCrossStatRespVO> getCrossStat(@Valid SurveyStatisticsCrossReqVO reqVO) {
        return success(statisticsService.getCrossStat(reqVO, getLoginUserId()));
    }

    @GetMapping("/evaluation")
    @Operation(summary = "查询测评汇总")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:answer:query')")
    public CommonResult<SurveyEvaluationStatRespVO> getEvaluationStat(@RequestParam("surveyId") Long surveyId) {
        return success(statisticsService.getEvaluationStat(surveyId, getLoginUserId()));
    }

    @PostMapping("/export-word")
    @Operation(summary = "导出 Word 统计报告")
    @PreAuthorize("@ss.hasPermission('survey:answer:export')")
    @ApiAccessLog(operateType = EXPORT, sanitizeKeys = {"chartImages"}) // 图片内容过大，不记录到访问日志
    public void exportWordReport(@Valid @RequestBody SurveyStatisticsExportWordReqVO reqVO,
                                 HttpServletResponse response) throws IOException {
        SurveyDO survey = surveyService.getSurvey(reqVO.getSurveyId(), getLoginUserId());
        byte[] content = statisticsService.exportWordReport(reqVO, getLoginUserId());
        ServletUtils.writeAttachment(response, FileNameUtil.cleanInvalid(survey.getTitle()) + "_统计报告.docx",
                ContentTypeEnum.DOCX.getType(), content);
    }

}
