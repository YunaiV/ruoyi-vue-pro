package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

@Schema(description = "管理后台 - 受理货主自建订单 Request VO")
@Data
public class TmsOrderAcceptReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "命中应收价格协议编号快照", example = "1024")
    private Long priceAgreementId;

    @Schema(description = "计划应收，单位：分", example = "780000")
    @PositiveOrZero(message = "计划应收不能小于 0")
    private Long receivableAmount;

}
