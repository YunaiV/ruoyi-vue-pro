package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 可派司机列表 Request VO")
@Data
public class TmsDispatchDriverListReqVO {

    @Schema(description = "承运商编号，自营为空", example = "1024")
    private Long carrierId;

    @Schema(description = "计划发车时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime planDepartTime;

}
