package cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 课时学习明细 Response VO")
@Data
public class LmsLessonRecordRespVO {

    // ========== 仅观看记录分页返回 ==========

    @Schema(description = "课时记录编号", example = "1024")
    private Long id;

    @Schema(description = "选课编号", example = "1024")
    private Long enrollmentId;

    @Schema(description = "学员用户编号", example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "计划编号，0 表示自主选课", example = "0")
    private Long planId;

    @Schema(description = "计划名称", example = "新员工培训")
    private String planName;

    // ========== 课时学习明细 ==========

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long lessonId;

    @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
    private String lessonName;

    @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "课时时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "600")
    private Integer duration;

    @Schema(description = "有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "300")
    private Integer effectiveDuration;

    @Schema(description = "最远观看位置，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "300")
    private Integer maxWatchedPosition;

    @Schema(description = "续播位置，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "280")
    private Integer lastPosition;

    @Schema(description = "学习进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.00")
    private BigDecimal progress;

    @Schema(description = "是否完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean finished;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "最近有效心跳时间")
    private LocalDateTime lastHeartbeatTime;

    @Schema(description = "核销人用户编号", example = "1")
    private Long verifyUserId;

    @Schema(description = "核销人昵称", example = "李四")
    private String verifyUserNickname;

    @Schema(description = "核销时间")
    private LocalDateTime verifyTime;

    @Schema(description = "核销原因", example = "线下已完成")
    private String verifyReason;

}
