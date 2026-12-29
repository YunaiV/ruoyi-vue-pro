package cn.iocoder.yudao.module.survey.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeSummaryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - SURVEY 问卷首页")
@RestController
@RequestMapping("/survey/home")
@Validated
public class SurveyHomeController {

    /**
     * 最近编辑的问卷数量
     */
    private static final int RECENT_LIMIT = 8;
    /**
     * 回收趋势的天数：近 7 天
     */
    private static final int TREND_DAYS_WEEK = 7;
    /**
     * 回收趋势的天数：近 30 天
     */
    private static final int TREND_DAYS_MONTH = 30;

    @Resource
    private SurveyStatisticsService statisticsService;
    @Resource
    private SurveyService surveyService;

    @GetMapping("/get-summary")
    @Operation(summary = "查询我的问卷概要")
    public CommonResult<SurveyHomeSummaryRespVO> getSummary() {
        return success(statisticsService.getHomeSummary(getLoginUserId()));
    }

    @GetMapping("/get-trend")
    @Operation(summary = "查询我的问卷回收趋势")
    @Parameter(name = "days", description = "天数，7 或 30；其他取值按 7 处理", example = "7")
    public CommonResult<List<SurveyHomeTrendRespVO>> getTrend(@RequestParam(value = "days", defaultValue = "7") Integer days) {
        return success(statisticsService.getHomeTrendList(
                days == TREND_DAYS_MONTH ? TREND_DAYS_MONTH : TREND_DAYS_WEEK, getLoginUserId()));
    }

    @GetMapping("/recent-list")
    @Operation(summary = "查询我最近编辑的问卷列表")
    @Parameter(name = "status", description = "状态，参见 SurveyStatusEnum 枚举", example = "0")
    public CommonResult<List<SurveyRespVO>> getRecentList(
            @RequestParam(value = "status", required = false) @InEnum(SurveyStatusEnum.class) Integer status) {
        List<SurveyDO> surveys = surveyService.getRecentSurveyList(status, RECENT_LIMIT, getLoginUserId());
        return success(surveyService.buildSurveyVOList(surveys, getLoginUserId()));
    }

}
