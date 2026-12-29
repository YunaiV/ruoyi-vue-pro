package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - 我的答卷详情 Response VO")
@Data
public class SurveyPortalAnswerDetailRespVO {

    @Schema(description = "提交时所属版本的问卷内容，不含计分规则", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

    @Schema(description = "答案", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    private Map<String, Object> answers;

    @Schema(description = "测评结果，仅结果页为测评结果时返回")
    private SurveyScoreResult evaluation;

    @Schema(description = "提交时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

}
