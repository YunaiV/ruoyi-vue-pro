package cn.iocoder.yudao.module.erp.controller.admin.sale.vo.out;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - ERP 销售出库分页 Request VO")
@Data
public class ErpSaleOutPageReqVO extends PageParam {

    /**
     * 收款状态：未收款
     */
    public static final Integer RECEIPT_STATUS_NONE = 0;
    /**
     * 收款状态：部分收款
     */
    public static final Integer RECEIPT_STATUS_PART = 1;
    /**
     * 收款状态：全部收款
     */
    public static final Integer RECEIPT_STATUS_ALL = 2;

    @Schema(description = "销售单编号", example = "XS001")
    private String no;

    @Schema(description = "客户编号", example = "1724")
    private Long customerId;

    @Schema(description = "出库时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "出库时间范围格式不正确")
    private LocalDateTime[] outTime;

    @Schema(description = "备注", example = "你猜")
    private String remark;

    @Schema(description = "出库状态，参见 ErpAuditStatus 枚举", example = "10")
    private Integer status;

    @Schema(description = "创建者", example = "666")
    private String creator;

    @Schema(description = "产品编号", example = "1")
    private Long productId;

    @Schema(description = "仓库编号", example = "1")
    private Long warehouseId;

    @Schema(description = "结算账号编号", example = "1")
    private Long accountId;

    @Schema(description = "收款状态", example = "1")
    private Integer receiptStatus;

    @Schema(description = "是否可收款", example = "true")
    private Boolean receiptEnable; // 对应 receiptStatus = [0, 1]

    @Schema(description = "销售单号", example = "1")
    private String orderNo;

}