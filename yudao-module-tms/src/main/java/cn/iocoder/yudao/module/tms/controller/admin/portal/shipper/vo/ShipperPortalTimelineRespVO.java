package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 货主端轨迹时间轴 Response VO")
@Data
public class ShipperPortalTimelineRespVO {

    @Schema(description = "批次序号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer batchIndex;

    @Schema(description = "批次数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000")
    private BigDecimal batchQuantity;

    @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer measureType;

    @Schema(description = "节点", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Node> nodes;

    @Schema(description = "管理后台 - 货主端轨迹节点 Response VO")
    @Data
    public static class Node {

        @Schema(description = "节点类型，参见 TmsTrackEventTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer nodeType;

        @Schema(description = "节点名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "已提货")
        private String nodeName;

        @Schema(description = "城市", example = "上海市")
        private String city;

        @Schema(description = "节点时间")
        private LocalDateTime nodeTime;

        @Schema(description = "是否已完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean finished;

    }

}
