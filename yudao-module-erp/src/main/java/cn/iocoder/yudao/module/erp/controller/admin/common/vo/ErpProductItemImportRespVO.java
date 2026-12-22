package cn.iocoder.yudao.module.erp.controller.admin.common.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * ERP 单据产品明细 Excel 导入解析结果 VO
 *
 * 字段名与前端明细表格的行字段保持一致，便于直接回填
 */
@Schema(description = "管理后台 - ERP 单据产品明细导入结果 VO")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpProductItemImportRespVO {

    @Schema(description = "明细编号，导入解析时为空", example = "1024")
    private Long id;

    @Schema(description = "产品编号", example = "3113")
    private Long productId;

    @Schema(description = "产品单位编号", example = "1024")
    private Long productUnitId;

    @Schema(description = "产品单位名称", example = "盒")
    private String productUnitName;

    @Schema(description = "产品条码", example = "A9985")
    private String productBarCode;

    @Schema(description = "产品单价", example = "100.00")
    private BigDecimal productPrice;

    @Schema(description = "库存数量", example = "100.00")
    private BigDecimal stockCount;

    @Schema(description = "数量", example = "10")
    private BigDecimal count;

    @Schema(description = "实盘数量", example = "10")
    private BigDecimal actualCount;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "仓库编号", example = "3113")
    private Long warehouseId;

    @Schema(description = "仓库名称", example = "李四")
    private String warehouseName;

    @Schema(description = "调出仓库编号", example = "3113")
    private Long fromWarehouseId;

    @Schema(description = "调出仓库名称", example = "上海仓")
    private String fromWarehouseName;

    @Schema(description = "调入仓库编号", example = "888")
    private Long toWarehouseId;

    @Schema(description = "调入仓库名称", example = "北京仓")
    private String toWarehouseName;

    @Schema(description = "税率", example = "10")
    private BigDecimal taxPercent;

    @Schema(description = "产品金额", example = "100.00")
    private BigDecimal totalProductPrice;

    @Schema(description = "税额", example = "13.00")
    private BigDecimal taxPrice;

    @Schema(description = "总金额", example = "113.00")
    private BigDecimal totalPrice;

}
