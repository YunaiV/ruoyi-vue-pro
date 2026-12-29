package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的考前确认 Response VO")
@Data
public class ExamPortalPreCheckRespVO extends ExamPortalExamRespVO {

    @Schema(description = "考前须知", example = "请独立作答")
    private String notice;

    @Schema(description = "总题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "35")
    private Integer questionCount;

    @Schema(description = "最短交卷时间，单位：分钟；0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer minSubmitMinutes;

    @Schema(description = "切屏上限；0 表示只记录", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer maxSwitchCount;

    @Schema(description = "是否只允许一个设备答题", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean singleSession;

}
