package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.returns;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - ERP 采购退货分页 Request VO")
@Data
public class ErpPurchaseReturnPageReqVO extends PageParam {

    /**
     * 退款状态：未退款
     */
    public static final Integer REFUND_STATUS_NONE = 0;
    /**
     * 退款状态：部分退款
     */
    public static final Integer REFUND_STATUS_PART = 1;
    /**
     * 退款状态：全部退款
     */
    public static final Integer REFUND_STATUS_ALL = 2;

    @Schema(description = "采购单编号", example = "XS001")
    private String no;

    @Schema(description = "供应商编号", example = "1724")
    private Long supplierId;

    @Schema(description = "退货时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "退货时间范围格式不正确")
    private LocalDateTime[] returnTime;

    @Schema(description = "备注", example = "你猜")
    private String remark;

    @Schema(description = "退货状态，参见 ErpAuditStatus 枚举", example = "10")
    private Integer status;

    @Schema(description = "创建者", example = "666")
    private String creator;

    @Schema(description = "产品编号", example = "1")
    private Long productId;

    @Schema(description = "仓库编号", example = "1")
    private Long warehouseId;

    @Schema(description = "结算账号编号", example = "1")
    private Long accountId;

    @Schema(description = "采购单号", example = "1")
    private String orderNo;

    @Schema(description = "退款状态", example = "1")
    private Integer refundStatus;

    @Schema(description = "是否可退款", example = "true")
    private Boolean refundEnable; // 对应 refundStatus = [0, 1]

}