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

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer auditStatus;

    @Schema(description = "审核意见；没有审核结论时为空", example = "材料齐全")
    private String reviewRemark;

    @Schema(description = "签到核销码；没有开启签到核销，或答卷不是有效状态时为空", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "核销时间；未核销时为空")
    private LocalDateTime checkInTime;

}
