package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 货主常用地址新增/修改 Request VO")
@Data
public class TmsCustomerAddressSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "货主编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "货主编号不能为空")
    private Long customerId;

    @Schema(description = "类型，字典 tms_customer_address_type",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "类型不能为空")
    @InDict(type = DictTypeConstants.CUSTOMER_ADDRESS_TYPE)
    private Integer addressType;

    @Schema(description = "装卸点名称", example = "华东特种钢材")
    @Size(max = 128, message = "装卸点名称长度不能超过 128 个字符")
    private String siteName;

    @Schema(description = "联系人", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "联系人不能为空")
    @Size(max = 64, message = "联系人长度不能超过 64 个字符")
    private String contactName;

    @Schema(description = "联系手机", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "联系手机不能为空")
    @Size(max = 20, message = "联系手机长度不能超过 20 个字符")
    private String contactMobile;

    @Schema(description = "区县编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "区县编号不能为空")
    private Integer areaId;

    @Schema(description = "详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @NotBlank(message = "详细地址不能为空")
    @Size(max = 255, message = "详细地址长度不能超过 255 个字符")
    private String address;

    @Schema(description = "经度 GCJ-02", example = "121.473701")
    @DecimalMin(value = "-180", message = "经度不能小于 -180")
    @DecimalMax(value = "180", message = "经度不能大于 180")
    private BigDecimal longitude;

    @Schema(description = "纬度 GCJ-02", example = "31.230416")
    @DecimalMin(value = "-90", message = "纬度不能小于 -90")
    @DecimalMax(value = "90", message = "纬度不能大于 90")
    private BigDecimal latitude;

    @Schema(description = "是否默认", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否默认不能为空")
    private Boolean defaultStatus;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
