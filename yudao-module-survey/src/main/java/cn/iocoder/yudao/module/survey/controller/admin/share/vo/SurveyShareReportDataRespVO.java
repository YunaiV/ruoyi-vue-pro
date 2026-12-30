package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "匿名访问 - 公开统计报表数据 Response VO")
@Data
public class SurveyShareReportDataRespVO {

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "满意度调查")
    private String title;

    @Schema(description = "问卷简介", example = "感谢参与")
    private String description;

    @Schema(description = "答卷是否按匿名处理", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "有效答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long answerCount;

    @Schema(description = "数据概览，不返回渠道、设备、地域等分布", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveyStatisticsOverviewRespVO overview;

    @Schema(description = "近 30 天的回收趋势，按日期升序", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyStatisticsTrendRespVO> trend;

    @Schema(description = "分题统计，不含已删除的题目；文本题只返回高频词，不返回作答内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuestionStatRespVO> questions;

    @Schema(description = "测评汇总，没有开启过测评时为空")
    private SurveyEvaluationStatRespVO evaluation;

}
