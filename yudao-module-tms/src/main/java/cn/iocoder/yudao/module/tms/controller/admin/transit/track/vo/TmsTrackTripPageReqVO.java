package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 在途车次分页 Request VO")
@Data
public class TmsTrackTripPageReqVO extends PageParam {

    @Schema(description = "派车单号或订单号", example = "TR202612240001")
    private String keyword;

    @Schema(description = "主车车牌快照", example = "NO202612240001")
    private String vehicleNo;

    @Schema(description = "货主编号", example = "1024")
    private Long customerId;

    @Schema(description = "最新节点操作来源，参见 TmsExceptionReportSourceEnum 枚举", example = "10")
    @InEnum(TmsExceptionReportSourceEnum.class)
    private Integer operatorSource;

    @Schema(description = "状态，参见 TmsTripStatusEnum 枚举", example = "10")
    @InEnum(TmsTripStatusEnum.class)
    private Integer status;

    @Schema(description = "是否仅看停滞超时", example = "true")
    private Boolean delayed;

}
