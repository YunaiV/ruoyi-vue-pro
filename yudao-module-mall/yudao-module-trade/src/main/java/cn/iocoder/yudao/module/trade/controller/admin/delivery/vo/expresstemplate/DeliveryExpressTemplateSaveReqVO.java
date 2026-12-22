package cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.expresstemplate;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.trade.enums.delivery.DeliveryExpressChargeModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 快递运费模板创建/修改 Request VO")
@Data
public class DeliveryExpressTemplateSaveReqVO {

    @Schema(description = "编号，更新时必填，新增时忽略", example = "371")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "王五")
    @NotNull(message = "模板名称不能为空")
    private String name;

    @Schema(description = "配送计费方式，参见 DeliveryExpressChargeModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "配送计费方式 1:按件 2:按重量 3:按体积不能为空")
    @InEnum(DeliveryExpressChargeModeEnum.class)
    private Integer chargeMode;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排序不能为空")
    private Integer sort;

    @Schema(description = "区域运费列表")
    @Valid
    private List<DeliveryExpressTemplateChargeSaveReqVO> charges;

    @Schema(description = "包邮区域列表")
    @Valid
    private List<DeliveryExpressTemplateFreeSaveReqVO> frees;

}
