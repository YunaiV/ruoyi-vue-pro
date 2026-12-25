package cn.iocoder.yudao.module.mes.controller.admin.dv.checkrecord.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.dv.MesDvCheckRecordStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 设备点检记录分页 Request VO")
@Data
public class MesDvCheckRecordPageReqVO extends PageParam {

    @Schema(description = "点检计划编号", example = "1")
    private Long planId;

    @Schema(description = "设备编号", example = "1")
    private Long machineryId;

    @Schema(description = "点检人编号", example = "1")
    private Long userId;

    @Schema(description = "状态，参见 MesDvCheckRecordStatusEnum 枚举", example = "10")
    @InEnum(MesDvCheckRecordStatusEnum.class)
    private Integer status;

    @Schema(description = "点检时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "点检时间范围格式不正确")
    private LocalDateTime[] checkTime;

}
