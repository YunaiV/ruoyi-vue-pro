package cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 异常理赔 Response VO")
@Data
public class TmsExceptionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "异常单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String no;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "车次编号", example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", example = "TR202612240001")
    private String tripNo;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer type;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime occurTime;

    @Schema(description = "异常描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "异常描述")
    private String description;

    @Schema(description = "现场照片")
    private List<String> fileUrls;

    @Schema(description = "上报来源，参见 TmsExceptionReportSourceEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer reportSource;

    @Schema(description = "状态，参见 TmsExceptionStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "责任方类型，参见 TmsExceptionLiableTypeEnum 枚举", example = "10")
    private Integer liableType;

    @Schema(description = "责任方编号", example = "1024")
    private Long liableId;

    @Schema(description = "责任方名称", example = "申通干线外协")
    private String liableName;

    @Schema(description = "审核人", example = "1024")
    private Long auditUserId;

    @Schema(description = "审核人名称", example = "李主管")
    private String auditUserName;

    @Schema(description = "审核时间")
    private LocalDateTime auditTime;

    @Schema(description = "审核意见", example = "随便")
    private String auditRemark;

    @Schema(description = "上报人名称", example = "王师傅")
    private String reporterName;

    @Schema(description = "应收影响，单位：分；无费用权限时为空", example = "-50000")
    private Long receivableAmount;

    @Schema(description = "应付影响，单位：分；无费用权限时为空", example = "-50000")
    private Long payableAmount;

    @Schema(description = "关联费用是否已入账", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean billed;

    @Schema(description = "关联费用；无费用权限时为空")
    private List<Fee> fees;

    @Schema(description = "车次订单，用于定责时选择归属")
    private List<OrderItem> orders;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 异常关联费用 Response VO")
    @Data
    public static class Fee {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer direction;

        @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
        private Integer partyType;

        @Schema(description = "往来方名称快照", example = "华东特种钢材")
        private String partyName;

        @Schema(description = "订单编号", example = "1024")
        private Long orderId;

        @Schema(description = "车次编号", example = "1024")
        private Long tripId;

        @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer feeType;

        @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long amount;

        @Schema(description = "对账单编号", example = "1024")
        private Long statementId;

        @Schema(description = "对账单号", example = "ST202612240001")
        private String statementNo;

    }

    @Schema(description = "管理后台 - 车次订单 Response VO")
    @Data
    public static class OrderItem {

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
        private String no;

        @Schema(description = "货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
        private String customerName;

    }

}
