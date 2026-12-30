package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 经停站到达 Request VO")
@Data
public class TmsTripStopArriveReqVO {

    @Schema(description = "经停站编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "经停站编号不能为空")
    private Long stopId;

    @Schema(description = "到达时间，默认当前时间")
    private LocalDateTime arriveTime;

    @Schema(description = "经度", example = "121.102345")
    private BigDecimal longitude;

    @Schema(description = "纬度", example = "31.304512")
    private BigDecimal latitude;

    @Schema(description = "是否确认跳站", example = "false")
    private Boolean confirmSkip;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
