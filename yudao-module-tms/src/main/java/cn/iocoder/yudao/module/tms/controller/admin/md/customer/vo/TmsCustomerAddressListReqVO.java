package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 货主常用地址列表 Request VO")
@Data
public class TmsCustomerAddressListReqVO {

    @Schema(description = "货主编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "货主编号不能为空")
    private Long customerId;

    @Schema(description = "类型，字典 tms_customer_address_type", example = "1")
    @InDict(type = DictTypeConstants.CUSTOMER_ADDRESS_TYPE)
    private Integer addressType;

}
