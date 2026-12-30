package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 司机端异常 Response VO")
@Data
public class DriverPortalExceptionRespVO extends DriverPortalExceptionPageRespVO {

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "厂区排队")
    private String description;

    @Schema(description = "照片编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Integer> photoIds;

}
