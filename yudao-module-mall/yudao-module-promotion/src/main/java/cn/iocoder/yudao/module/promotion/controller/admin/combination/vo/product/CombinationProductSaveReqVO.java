package cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 拼团商品新增/修改 Request VO")
@Data
public class CombinationProductSaveReqVO {

    @Schema(description = "商品 SPU 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "30563")
    @NotNull(message = "商品 spuId 不能为空")
    private Long spuId;

    @Schema(description = "商品 SKU 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "30563")
    @NotNull(message = "商品 skuId 不能为空")
    private Long skuId;

    @Schema(description = "拼团价格，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "27682")
    @NotNull(message = "拼团价格不能为空")
    private Integer combinationPrice;

}
