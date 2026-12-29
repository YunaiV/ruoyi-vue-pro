package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 场次考勤 Response VO")
@Data
public class LmsTeachingAttendanceRespVO {

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "学员状态，参见 LmsPlanUserStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer planUserStatus;

    @Schema(description = "考勤状态，参见 LmsAttendanceStatusEnum 枚举，为空表示未签到", example = "1")
    private Integer status;

    @Schema(description = "签到时间")
    private LocalDateTime signInTime;

    @Schema(description = "签退时间")
    private LocalDateTime signOutTime;

    @Schema(description = "参与时长，单位：秒", example = "3600")
    private Integer duration;

    @Schema(description = "签到方式，参见 LmsSignTypeEnum 枚举", example = "1")
    private Integer signType;

    @Schema(description = "修正说明", example = "补签")
    private String remark;

}
