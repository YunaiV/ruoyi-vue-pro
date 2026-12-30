package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 车次轨迹 Response VO")
@Data
public class TmsTrackTrailRespVO {

    @Schema(description = "轨迹点", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Point> points;

    @Schema(description = "管理后台 - 轨迹点 Response VO")
    @Data
    public static class Point {

        @Schema(description = "经度", requiredMode = Schema.RequiredMode.REQUIRED, example = "121.102345")
        private BigDecimal longitude;

        @Schema(description = "纬度", requiredMode = Schema.RequiredMode.REQUIRED, example = "31.304512")
        private BigDecimal latitude;

        @Schema(description = "时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime time;

        @Schema(description = "位置描述", example = "昆山花桥服务区")
        private String address;

    }

}
