package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.product;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - MES 工艺路线产品 Response VO")
@Data
public class MesProRouteProductRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "工艺路线编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long routeId;

    @Schema(description = "产品物料编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long itemId;

    @Schema(description = "产品物料编码", example = "P001")
    private String itemCode;

    @Schema(description = "产品物料名称", example = "成品A")
    private String itemName;

    @Schema(description = "规格型号", example = "100x200mm")
    private String specification;

    @Schema(description = "单位名称", example = "个")
    private String unitName;

    @Schema(description = "生产数量", example = "100")
    private Integer quantity;

    @Schema(description = "生产用时", example = "60.00")
    private BigDecimal productionTime;

    @Schema(description = "时间单位，参见 MesTimeUnitTypeEnum 枚举", example = "MINUTE")
    private String timeUnitType;

    @Schema(description = "备注", example = "测试备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
