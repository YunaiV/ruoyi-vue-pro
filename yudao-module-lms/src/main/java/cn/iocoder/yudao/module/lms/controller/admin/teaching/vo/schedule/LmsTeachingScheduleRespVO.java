package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 授课安排 Response VO")
@Data
public class LmsTeachingScheduleRespVO {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "计划名称", example = "新员工入职培训")
    private String planName;

    @Schema(description = "计划状态，参见 LmsPlanStatusEnum 枚举", example = "1")
    private Integer planStatus;

    @Schema(description = "关联课程编号", example = "0")
    private Long courseId;

    @Schema(description = "关联课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "日程标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班典礼")
    private String title;

    @Schema(description = "排课类型，参见 LmsPlanScheduleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "是否必到场次", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean required;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "讲师编号", example = "1")
    private Long lecturerId;

    @Schema(description = "讲师姓名", example = "张三")
    private String lecturerName;

    @Schema(description = "线下地点", example = "A 座 301")
    private String location;

    @Schema(description = "直播平台，参见字典 lms_live_platform", example = "1")
    private String livePlatform;

    @Schema(description = "参会链接", example = "https://meeting.example.com/1")
    private String joinUrl;

    @Schema(description = "回放地址", example = "https://meeting.example.com/replay/1")
    private String replayUrl;

    @Schema(description = "签到开放时间")
    private LocalDateTime signInStartTime;

    @Schema(description = "签到关闭时间")
    private LocalDateTime signInEndTime;

    @Schema(description = "排课状态，参见 LmsPlanScheduleStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

}
