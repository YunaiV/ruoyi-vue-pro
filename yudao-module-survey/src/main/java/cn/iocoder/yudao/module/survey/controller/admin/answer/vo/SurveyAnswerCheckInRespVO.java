package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 答卷核销 Response VO")
@Data
public class SurveyAnswerCheckInRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerId;

    @Schema(description = "提交人；没有识别填写人时为空", example = "芋道")
    private String userName;

    @Schema(description = "核销码；开启签到核销之前提交的答卷为空", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "核销时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime checkInTime;

    @Schema(description = "是否重复核销；重复核销时返回错误码，因此核销成功时始终为 false", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean repeated;

}
