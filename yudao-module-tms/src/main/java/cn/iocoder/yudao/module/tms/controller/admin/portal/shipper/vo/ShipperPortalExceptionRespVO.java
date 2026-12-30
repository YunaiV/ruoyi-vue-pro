package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端异常进度 Response VO")
@Data
public class ShipperPortalExceptionRespVO {

    @Schema(description = "异常单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "EX202612240001")
    private String exceptionNo;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer exceptionType;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime occurTime;

    @Schema(description = "处理进度：处理中、已处理", requiredMode = Schema.RequiredMode.REQUIRED, example = "处理中")
    private String portalProgress;

    @Schema(description = "处理完成时间")
    private LocalDateTime closedTime;

}
