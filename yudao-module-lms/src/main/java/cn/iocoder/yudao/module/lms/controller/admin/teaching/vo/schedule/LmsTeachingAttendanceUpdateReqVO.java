package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsAttendanceStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 场次考勤修改 Request VO")
@Data
public class LmsTeachingAttendanceUpdateReqVO {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "排课编号不能为空")
    private Long scheduleId;

    @Schema(description = "学员用户编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2]")
    @NotEmpty(message = "学员用户编号列表不能为空")
    private List<@NotNull(message = "学员用户编号不能为空") Long> userIds;

    @Schema(description = "考勤状态，参见 LmsAttendanceStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "考勤状态不能为空")
    @InEnum(value = LmsAttendanceStatusEnum.class, message = "考勤状态必须是 {value}")
    private Integer status;

    @Schema(description = "修正说明", example = "现场补签")
    @Size(max = 255, message = "修正说明长度不能超过 255 个字符")
    private String remark;

}
