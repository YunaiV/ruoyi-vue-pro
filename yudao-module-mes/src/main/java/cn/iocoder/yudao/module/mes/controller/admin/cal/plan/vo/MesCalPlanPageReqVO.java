package cn.iocoder.yudao.module.mes.controller.admin.cal.plan.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.cal.MesCalPlanStatusEnum;
import cn.iocoder.yudao.module.mes.enums.cal.MesCalShiftTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MES 排班计划分页 Request VO")
@Data
public class MesCalPlanPageReqVO extends PageParam {

    @Schema(description = "计划编码", example = "PLAN001")
    private String code;

    @Schema(description = "计划名称", example = "2024年排班")
    private String name;

    @Schema(description = "轮班方式，参见 MesCalShiftTypeEnum 枚举", example = "1")
    @InEnum(MesCalShiftTypeEnum.class)
    private Integer shiftType;

    @Schema(description = "状态，参见 MesCalPlanStatusEnum 枚举", example = "0")
    @InEnum(MesCalPlanStatusEnum.class)
    private Integer status;

    @Schema(description = "班组类型", example = "1")
    private Integer calendarType;

    @Schema(description = "开始日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "开始日期范围格式不正确")
    private LocalDateTime[] startDate;

    @Schema(description = "结束日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "结束日期范围格式不正确")
    private LocalDateTime[] endDate;

}
