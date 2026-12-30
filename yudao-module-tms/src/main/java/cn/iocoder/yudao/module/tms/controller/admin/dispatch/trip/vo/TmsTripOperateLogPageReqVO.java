package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - TMS 派车单操作日志分页 Request VO")
@Data
public class TmsTripOperateLogPageReqVO extends PageParam {

    @Schema(description = "派车单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "派车单编号不能为空")
    private Long tripId;

}
