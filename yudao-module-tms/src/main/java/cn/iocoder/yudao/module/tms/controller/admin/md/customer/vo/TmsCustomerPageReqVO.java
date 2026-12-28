package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 货主分页 Request VO")
@Data
public class TmsCustomerPageReqVO extends PageParam {

    @Schema(description = "名称或编码", example = "钢材")
    private String keyword;

    @Schema(description = "联系手机", example = "15601691300")
    private String contactMobile;

    @Schema(description = "默认结算方式，参见 TmsSettlementMethodEnum 枚举", example = "1")
    @InEnum(TmsSettlementMethodEnum.class)
    private Integer settlementMethod;

    @Schema(description = "负责业务员", example = "1024")
    private Long principalUserId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
