package cn.iocoder.yudao.module.wms.controller.admin.order.receipt.vo.order;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsReceiptOrderTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - WMS 入库单分页 Request VO")
@Data
public class WmsReceiptOrderPageReqVO extends PageParam {

    @Schema(description = "入库单号", example = "RK202605110001")
    private String no;

    @Schema(description = "单据状态，参见 WmsOrderStatusEnum 枚举", example = "0")
    @InEnum(WmsOrderStatusEnum.class)
    private Integer status;

    @Schema(description = "仓库编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "供应商编号", example = "1024")
    private Long merchantId;

    @Schema(description = "单据日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "单据日期范围格式不正确")
    private LocalDateTime[] orderTime;

    @Schema(description = "最小数量", example = "1.00")
    private BigDecimal totalQuantityMin;

    @Schema(description = "最大数量", example = "100.00")
    private BigDecimal totalQuantityMax;

    @Schema(description = "最小总金额", example = "1.00")
    private BigDecimal totalPriceMin;

    @Schema(description = "最大总金额", example = "1000.00")
    private BigDecimal totalPriceMax;

    @Schema(description = "入库类型，参见 WmsReceiptOrderTypeEnum 枚举", example = "101")
    @InEnum(WmsReceiptOrderTypeEnum.class)
    private Integer type;

    @Schema(description = "业务单号", example = "PO202605110001")
    private String bizOrderNo;

    @Schema(description = "创建用户", example = "1")
    private String creator;

    @Schema(description = "更新用户", example = "1")
    private String updater;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

    @Schema(description = "更新时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "更新时间范围格式不正确")
    private LocalDateTime[] updateTime;

}
