package cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 承运商分页 Request VO")
@Data
public class TmsCarrierPageReqVO extends PageParam {

    @Schema(description = "名称或编码", example = "申通")
    private String keyword;

    @Schema(description = "类型，字典 tms_carrier_type", example = "1")
    @InDict(type = DictTypeConstants.CARRIER_TYPE)
    private Integer carrierType;

    @Schema(description = "联系手机", example = "15601691300")
    private String contactMobile;

    @Schema(description = "默认结算方式，参见 TmsSettlementMethodEnum 枚举", example = "1")
    @InEnum(TmsSettlementMethodEnum.class)
    private Integer settlementMethod;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
