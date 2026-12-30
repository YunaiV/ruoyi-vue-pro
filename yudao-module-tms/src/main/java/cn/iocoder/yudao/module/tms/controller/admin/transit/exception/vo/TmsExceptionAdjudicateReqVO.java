package cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionLiableTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 异常定责 Request VO")
@Data
public class TmsExceptionAdjudicateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "责任方类型，参见 TmsExceptionLiableTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "责任方类型不能为空")
    @InEnum(TmsExceptionLiableTypeEnum.class)
    private Integer liableType;

    @Schema(description = "应收影响，单位：分；加收为正、赔付为负", example = "-50000")
    private Long receivableAmount;

    @Schema(description = "应付影响，单位：分；扣款为负", example = "-50000")
    private Long payableAmount;

    @Schema(description = "是否确认无法定位到订单", example = "false")
    private Boolean orderUnlocatable;

    @Schema(description = "审核意见", requiredMode = Schema.RequiredMode.REQUIRED, example = "随便")
    @NotBlank(message = "审核意见不能为空")
    @Size(max = 500, message = "审核意见长度不能超过 500 个字符")
    private String auditRemark;

}
