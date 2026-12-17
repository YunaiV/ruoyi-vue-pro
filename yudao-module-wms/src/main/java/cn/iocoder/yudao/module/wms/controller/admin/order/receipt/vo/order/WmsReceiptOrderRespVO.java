package cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.detail.WmsReceiptOrderDetailRespVO;
import cn.iocoder.yudao.module.wms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - WMS 入库单 Response VO")
@Data
@ExcelIgnoreUnannotated
public class WmsReceiptOrderRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "入库单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "RK202605110001")
    @ExcelProperty("入库单号")
    private String no;

    @Schema(description = "入库类型，参见 WmsReceiptOrderTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "101")
    @ExcelProperty(value = "入库类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.RECEIPT_ORDER_TYPE)
    private Integer type;

    @Schema(description = "单据日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("单据日期")
    private LocalDateTime orderTime;

    @Schema(description = "入库状态，参见 WmsOrderStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty(value = "入库状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.ORDER_STATUS)
    private Integer status;

    @Schema(description = "业务单号", example = "PO202605110001")
    @ExcelProperty("业务单号")
    private String bizOrderNo;

    @Schema(description = "供应商编号", example = "1024")
    private Long merchantId;

    @Schema(description = "供应商名称", example = "某某公司")
    @ExcelProperty("供应商")
    private String merchantName;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "仓库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long warehouseId;

    @Schema(description = "仓库名称", example = "北京仓")
    @ExcelProperty("仓库")
    private String warehouseName;

    @Schema(description = "入库数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.00")
    @ExcelProperty("入库数量")
    private BigDecimal totalQuantity;

    @Schema(description = "总金额", example = "1000.00")
    @ExcelProperty("总金额")
    private BigDecimal totalPrice;

    @Schema(description = "入库明细")
    private List<WmsReceiptOrderDetailRespVO> details;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    @Schema(description = "创建者", example = "1")
    private String creator;
    @Schema(description = "创建者名称", example = "芋道")
    private String creatorName;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

    @Schema(description = "更新者", example = "1")
    private String updater;
    @Schema(description = "更新者名称", example = "芋道")
    private String updaterName;

}
