package cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.expresstemplate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 快递运费模板的详细 Response VO")
@Data
public class DeliveryExpressTemplateDetailRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "371")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "王五")
    private String name;

    @Schema(description = "配送计费方式，参见 DeliveryExpressChargeModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer chargeMode;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "运费模板运费设置", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DeliveryExpressTemplateChargeRespVO> charges;

    @Schema(description = "运费模板包邮区域", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DeliveryExpressTemplateFreeRespVO> frees;

}
