package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Schema(description = "管理后台 - 货主端运费对账分页 Request VO")
@Data
public class ShipperPortalStatementPageReqVO extends PageParam {

    @Schema(description = "对账单号", example = "ST202612240001")
    private String statementNo;

    @Schema(description = "账期月份", example = "2026-12")
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "账期月份格式为 yyyy-MM")
    private String month;

    @Schema(description = "确认状态，参见 TmsCustomerConfirmStatusEnum 枚举", example = "10")
    @InEnum(TmsCustomerConfirmStatusEnum.class)
    private Integer portalStatus;

}
