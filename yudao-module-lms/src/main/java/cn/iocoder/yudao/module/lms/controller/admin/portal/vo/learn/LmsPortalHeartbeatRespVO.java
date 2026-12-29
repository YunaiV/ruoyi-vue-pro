package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - LMS 学习心跳 Response VO")
@Data
public class LmsPortalHeartbeatRespVO {

    @Schema(description = "最远观看位置，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "180")
    private Integer maxWatchedPosition;

    @Schema(description = "课时学习进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.00")
    private BigDecimal progress;

    @Schema(description = "课时是否完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean finished;

    @Schema(description = "课程进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    private BigDecimal enrollmentProgress;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer enrollmentStatus;

}
