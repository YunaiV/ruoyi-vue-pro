package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 授课安排分页 Request VO")
@Data
public class LmsTeachingSchedulePageReqVO extends PageParam {

    @Schema(description = "是否查看全部，需要对应权限", example = "false")
    private Boolean queryAll;

    @Schema(description = "日程标题，模糊匹配", example = "开班")
    private String title;

    @Schema(description = "排课类型，参见 LmsPlanScheduleTypeEnum 枚举", example = "1")
    @InEnum(value = LmsPlanScheduleTypeEnum.class, message = "排课类型必须是 {value}")
    private Integer type;

    @Schema(description = "排课状态，参见 LmsPlanScheduleStatusEnum 枚举", example = "0")
    @InEnum(value = LmsPlanScheduleStatusEnum.class, message = "排课状态必须是 {value}")
    private Integer status;

    @Schema(description = "开始时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "开始时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] startTime;

}
