package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 货主端对账明细分页 Request VO")
@Data
public class ShipperPortalStatementItemPageReqVO extends PageParam {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long statementId;

}
