package cn.iocoder.yudao.module.crm.controller.admin.customer.vo.limitconfig;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.crm.enums.customer.CrmCustomerLimitConfigTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 客户限制配置分页 Request VO")
@Data
public class CrmCustomerLimitConfigPageReqVO extends PageParam {

    @Schema(description = "规则类型，参见 CrmCustomerLimitConfigTypeEnum 枚举", example = "1")
    @InEnum(CrmCustomerLimitConfigTypeEnum.class)
    private Integer type;

}
