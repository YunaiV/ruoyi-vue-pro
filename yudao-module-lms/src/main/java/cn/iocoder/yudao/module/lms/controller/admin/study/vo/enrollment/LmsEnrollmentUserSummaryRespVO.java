package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学员学习总览 Response VO")
@Data
public class LmsEnrollmentUserSummaryRespVO {

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "总选课数，不含退课", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer totalCourseCount;

    @Schema(description = "已完课数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer finishedCourseCount;

    @Schema(description = "学习中数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer learningCourseCount;

    @Schema(description = "总有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "36000")
    private Long totalEffectiveDuration;

}
