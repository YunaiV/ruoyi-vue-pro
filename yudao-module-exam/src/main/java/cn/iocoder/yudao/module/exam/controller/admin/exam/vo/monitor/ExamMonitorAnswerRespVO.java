package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 在考监控答卷 Response VO")
@Data
public class ExamMonitorAnswerRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考生编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long candidateId;

    @Schema(description = "姓名", example = "芋道")
    private String nickname;

    @Schema(description = "部门名称", example = "生产制造部")
    private String deptName;

    @Schema(description = "第几次作答", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer attemptIndex;

    @Schema(description = "答卷状态，参见 ExamAnswerStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "已答题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "19")
    private Long answeredCount;

    @Schema(description = "总题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "35")
    private Integer totalCount;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime deadlineTime;

    @Schema(description = "交卷时间")
    private LocalDateTime submitTime;

    @Schema(description = "交卷方式，参见 ExamSubmitTypeEnum 枚举", example = "1")
    private Integer submitType;

    @Schema(description = "切屏次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer switchCount;

    @Schema(description = "最近心跳时间")
    private LocalDateTime lastHeartbeatTime;

    @Schema(description = "是否在线", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean online;

    @Schema(description = "考生 IP", example = "127.0.0.1")
    private String userIp;

    @Schema(description = "个人加时，单位：分钟", example = "10")
    private Integer extraMinutes;

}
