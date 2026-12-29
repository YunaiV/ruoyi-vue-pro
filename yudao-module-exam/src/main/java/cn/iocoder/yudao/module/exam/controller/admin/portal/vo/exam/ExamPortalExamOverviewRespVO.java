package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试中心的考试概览 Response VO")
@Data
public class ExamPortalExamOverviewRespVO {

    @Schema(description = "服务器时间，用于校准倒计时", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime serverTime;

    @Schema(description = "待考的考试数，包含未开始、待考、可补考", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer pendingCount;

    @Schema(description = "进行中的考试数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer answeringCount;

    @Schema(description = "已完成的考试数，包含待出分", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer finishedCount;

    @Schema(description = "已通过的考试数，只统计已公布的成绩", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer passedCount;

    @Schema(description = "进行中、待考的考试列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ExamPortalExamRespVO> exams;

}
