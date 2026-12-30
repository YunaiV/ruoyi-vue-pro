package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsTrackEventTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 在途节点新增/修改 Request VO")
@Data
public class TmsTrackEventCreateReqVO {

    @Schema(description = "车次编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "车次编号不能为空")
    private Long tripId;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "节点类型，只支持途经，参见 TmsTrackEventTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
    @NotNull(message = "节点类型不能为空")
    @InEnum(TmsTrackEventTypeEnum.class)
    private Integer eventType;

    @Schema(description = "实际发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "实际发生时间不能为空")
    private LocalDateTime eventTime;

    @Schema(description = "位置描述", example = "富锦路 888 号")
    @Size(max = 255, message = "位置描述长度不能超过 255 个字符")
    private String address;

    @Schema(description = "现场照片")
    @Size(max = 9, message = "现场照片最多 9 张")
    private List<String> fileUrls;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @AssertTrue(message = "只支持登记途经节点；发车、到达、装卸请使用派车单操作，签收请使用签收登记")
    @JsonIgnore
    public boolean isEventTypeValid() {
        return eventType == null || TmsTrackEventTypeEnum.PASS.getType().equals(eventType);
    }

}
