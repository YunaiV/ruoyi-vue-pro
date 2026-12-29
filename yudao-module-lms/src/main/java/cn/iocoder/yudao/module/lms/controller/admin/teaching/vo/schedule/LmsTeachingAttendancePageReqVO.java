package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 场次考勤分页 Request VO")
@Data
public class LmsTeachingAttendancePageReqVO extends PageParam {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "排课编号不能为空")
    private Long scheduleId;

    @Schema(description = "考勤状态，参见 LmsAttendanceStatusEnum 枚举，0 表示未签到", example = "1")
    private Integer status;

}
