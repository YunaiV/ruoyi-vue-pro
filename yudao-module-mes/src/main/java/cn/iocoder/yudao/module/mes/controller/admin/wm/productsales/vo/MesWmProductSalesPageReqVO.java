package cn.iocoder.yudao.module.mes.controller.admin.wm.productsales.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmProductSalesStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 销售出库单分页 Request VO")
@Data
public class MesWmProductSalesPageReqVO extends PageParam {

    @Schema(description = "出库单号", example = "PS2026030001")
    private String code;

    @Schema(description = "出库单名称", example = "产品出库单")
    private String name;

    @Schema(description = "销售订单编号", example = "SO202603010001")
    private String salesOrderCode;

    @Schema(description = "客户编号", example = "1")
    private Long clientId;

    @Schema(description = "状态，参见 MesWmProductSalesStatusEnum 枚举", example = "0")
    @InEnum(MesWmProductSalesStatusEnum.class)
    private Integer status;

    @Schema(description = "计划发货日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "计划发货日期范围格式不正确")
    private LocalDateTime[] shipmentDate;

}
