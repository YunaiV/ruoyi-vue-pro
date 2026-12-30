package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 司机端异常分页 Response VO")
@Data
public class DriverPortalExceptionPageRespVO {

    @Schema(description = "异常编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "异常单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "EX202612240001")
    private String exceptionNo;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer exceptionType;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TR202612240001")
    private String tripNo;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime occurTime;

    @Schema(description = "处理进度：处理中、已处理", requiredMode = Schema.RequiredMode.REQUIRED, example = "处理中")
    private String portalProgress;

}
