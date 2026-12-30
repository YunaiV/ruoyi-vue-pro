package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 在途节点 Response VO")
@Data
public class TmsTrackEventRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "车次编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long tripId;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "节点类型，参见 TmsTrackEventTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer eventType;

    @Schema(description = "实际发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime eventTime;

    @Schema(description = "操作来源，参见 TmsExceptionReportSourceEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer operatorSource;

    @Schema(description = "操作人", example = "王师傅")
    private String operatorName;

    @Schema(description = "经度", example = "10.500")
    private BigDecimal longitude;

    @Schema(description = "纬度", example = "10.500")
    private BigDecimal latitude;

    @Schema(description = "位置描述", example = "富锦路 888 号")
    private String address;

    @Schema(description = "现场照片")
    private List<String> fileUrls;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "是否补录", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean supplement;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
