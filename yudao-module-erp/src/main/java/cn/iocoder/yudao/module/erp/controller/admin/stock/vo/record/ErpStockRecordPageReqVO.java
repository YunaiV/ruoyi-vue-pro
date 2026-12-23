package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.record;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - ERP 产品库存明细分页 Request VO")
@Data
public class ErpStockRecordPageReqVO extends PageParam {

    @Schema(description = "产品编号", example = "10625")
    private Long productId;

    @Schema(description = "仓库编号", example = "32407")
    private Long warehouseId;

    @Schema(description = "业务类型，参见 ErpStockRecordBizTypeEnum 枚举", example = "10")
    @InEnum(ErpStockRecordBizTypeEnum.class)
    private Integer bizType;

    @Schema(description = "业务单号", example = "Z110")
    private String bizNo;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}