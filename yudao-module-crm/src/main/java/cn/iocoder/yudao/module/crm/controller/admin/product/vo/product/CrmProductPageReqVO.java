package cn.iocoder.yudao.module.crm.controller.admin.product.vo.product;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.crm.enums.product.CrmProductStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - CRM 产品分页 Request VO")
@Data
public class CrmProductPageReqVO extends PageParam {

    @Schema(description = "产品名称，模糊匹配", example = "李四")
    private String name;

    @Schema(description = "状态，参见 CrmProductStatusEnum 枚举", example = "1")
    @InEnum(CrmProductStatusEnum.class)
    private Integer status;

}
