package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 司机端货物 Response VO")
@Data
public class DriverPortalCargoRespVO {

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long orderId;

    @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
    private String orderNo;

    @Schema(description = "货物名称", example = "热轧卷板")
    private String goodsName;

    @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer measureType;

    @Schema(description = "主计量数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000")
    private BigDecimal quantity;

    @Schema(description = "装载件数", example = "10")
    private Integer count;

    @Schema(description = "是否大宗，需要磅单", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean bulk;

    @Schema(description = "货物类型，字典tms_goods_type", example = "1")
    private Integer goodsType;

    @Schema(description = "是否到付单，到付单请联系调度", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean collectOnDelivery;

    @Schema(description = "回单状态，参见 TmsReceiptStatusEnum 枚举", example = "0")
    private Integer podStatus;

    @Schema(description = "是否已传回单照片", example = "true")
    private Boolean podUploaded;

    @Schema(description = "是否已传磅单照片", example = "true")
    private Boolean weighbillUploaded;

    @Schema(description = "回单驳回原因", example = "照片模糊")
    private String podRemark;

}
