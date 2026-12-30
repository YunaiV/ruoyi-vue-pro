package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 阅卷答卷 Response VO；不返回成绩与及格线，避免影响打分")
@Data
public class ExamMarkAnswerRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;
    @Schema(description = "考试名称", example = "安全生产考核")
    private String examName;

    @Schema(description = "是否匿名阅卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean anonymous;
    @Schema(description = "考生姓名；匿名阅卷时为空", example = "芋道")
    private String nickname;
    @Schema(description = "考生部门；匿名阅卷时为空", example = "生产制造部")
    private String deptName;

    @Schema(description = "交卷时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime submitTime;

    @Schema(description = "未打分的题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long pendingCount;
    @Schema(description = "需要人工阅卷的题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long manualCount;

    @Schema(description = "阅卷状态，参见 ExamAnswerMarkStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer markStatus;

    @Schema(description = "阅卷人编号；待阅卷时为领取人，为空表示未领取", example = "1")
    private Long markerUserId;
    @Schema(description = "阅卷人姓名", example = "芋道")
    private String markerUserName;

    @Schema(description = "完成阅卷时间")
    private LocalDateTime markTime;

    @Schema(description = "答卷状态，参见 ExamAnswerStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer status;

    @Schema(description = "成绩是否已公布，包含整场公布与单份公布", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean scorePublished;

    @Schema(description = "成绩公布策略，参见 ExamScoreVisibleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer scoreVisibleType;

}
