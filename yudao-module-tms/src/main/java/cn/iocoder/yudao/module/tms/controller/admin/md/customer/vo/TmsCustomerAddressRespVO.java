package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 货主常用地址 Response VO")
@Data
public class TmsCustomerAddressRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "货主编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long customerId;

    @Schema(description = "类型，字典 tms_customer_address_type",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer addressType;

    @Schema(description = "装卸点名称", example = "华东特种钢材")
    private String siteName;

    @Schema(description = "联系人", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String contactName;

    @Schema(description = "联系手机", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    private String contactMobile;

    @Schema(description = "区县编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer areaId;

    @Schema(description = "地区名称", example = "上海市/上海市/宝山区")
    private String areaName;

    @Schema(description = "详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    private String address;

    @Schema(description = "经度 GCJ-02", example = "10.500")
    private BigDecimal longitude;

    @Schema(description = "纬度 GCJ-02", example = "10.500")
    private BigDecimal latitude;

    @Schema(description = "是否默认", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean defaultStatus;

    @Schema(description = "备注", example = "随便")
    private String remark;

}
