package cn.iocoder.yudao.module.mes.controller.admin.wm.outsourcereceipt.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmOutsourceReceiptStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 外协入库单分页 Request VO")
@Data
public class MesWmOutsourceReceiptPageReqVO extends PageParam {

    @Schema(description = "入库单编码", example = "OR2026030001")
    private String code;

    @Schema(description = "入库单名称", example = "外协加工入库单")
    private String name;

    @Schema(description = "供应商编号", example = "1")
    private Long vendorId;

    @Schema(description = "入库日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "入库日期范围格式不正确")
    private LocalDateTime[] receiptDate;

    @Schema(description = "状态，参见 MesWmOutsourceReceiptStatusEnum 枚举", example = "0")
    @InEnum(MesWmOutsourceReceiptStatusEnum.class)
    private Integer status;

    @Schema(description = "外协工单编码", example = "WO2026030001")
    private String workOrderCode;

}
