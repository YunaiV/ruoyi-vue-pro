package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "匿名访问 - 公开查询答卷 Response VO")
@Data
public class SurveyShareQueryAnswerRespVO {

    @Schema(description = "答卷编号，查询详情与修改时传回", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerId;

    @Schema(description = "答案，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    private Map<String, Object> answers;

    @Schema(description = "提交时间")
    private LocalDateTime endTime;

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer auditStatus;

    @Schema(description = "审核意见；没有审核结论时为空", example = "材料齐全")
    private String reviewRemark;

    @Schema(description = "签到核销码；没有开启签到核销时为空", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "核销时间；未核销时为空")
    private LocalDateTime checkInTime;

    @Schema(description = "答卷所属版本的问卷内容，只含可见题目", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

}
