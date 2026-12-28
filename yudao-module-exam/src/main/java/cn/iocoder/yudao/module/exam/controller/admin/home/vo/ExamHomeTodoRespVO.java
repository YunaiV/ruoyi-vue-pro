package cn.iocoder.yudao.module.exam.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试首页待办 Response VO；没有权限的列表返回空")
@Data
public class ExamHomeTodoRespVO {

    @Schema(description = "进行中的考试列表，最多 5 场")
    private List<OngoingExam> ongoingExams;

    @Schema(description = "待阅卷的考试列表，最多 5 场")
    private List<MarkingExam> markingExams;

    @Schema(description = "进行中的考试")
    @Data
    public static class OngoingExam {

        @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
        private String name;

        @Schema(description = "截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime endTime;

        @Schema(description = "应考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
        private Long candidateCount;

        @Schema(description = "正在答题的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "34")
        private Long answeringCount;

        @Schema(description = "已交卷的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "68")
        private Long submittedCount;

    }

    @Schema(description = "待阅卷的考试")
    @Data
    public static class MarkingExam {

        @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
        private String name;

        @Schema(description = "待阅卷的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
        private Long markingCount;

        @Schema(description = "最早的交卷时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime firstSubmitTime;

    }

}
