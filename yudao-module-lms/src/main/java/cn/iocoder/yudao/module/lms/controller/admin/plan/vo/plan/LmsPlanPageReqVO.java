package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 培训计划分页 Request VO")
@Data
public class LmsPlanPageReqVO extends PageParam {

    @Schema(description = "计划名称，模糊匹配", example = "新员工")
    private String name;

    @Schema(description = "计划状态，参见 LmsPlanStatusEnum 枚举", example = "1")
    @InEnum(value = LmsPlanStatusEnum.class, message = "计划状态必须是 {value}")
    private Integer status;

    @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举", example = "1")
    @InEnum(value = LmsPlanTrainModeEnum.class, message = "培训方式必须是 {value}")
    private Integer trainMode;

    @Schema(description = "入班方式，参见 LmsPlanJoinModeEnum 枚举", example = "1")
    @InEnum(value = LmsPlanJoinModeEnum.class, message = "入班方式必须是 {value}")
    private Integer joinMode;

    @Schema(description = "开始时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "开始时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] startTime;

}
