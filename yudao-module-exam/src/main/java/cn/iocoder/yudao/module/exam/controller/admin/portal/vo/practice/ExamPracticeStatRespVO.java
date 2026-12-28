package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考生端的刷题统计 Response VO")
@Data
public class ExamPracticeStatRespVO {

    @Schema(description = "累计刷题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "428")
    private Long totalCount;

    @Schema(description = "近 90 天的打卡天数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
    private Integer practiceDays;

    @Schema(description = "连续打卡天数；今天未刷题时，从昨天开始计算", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Integer continuousDays;

    @Schema(description = "正确率，单位：%；没有刷题时为空", example = "84.2")
    private BigDecimal rightRate;

    @Schema(description = "近 90 天的每日刷题数，按日期正序", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Day> days;

    @Schema(description = "每日刷题数")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Day {

        @Schema(description = "日期，格式为 yyyy-MM-dd", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-24")
        private String date;

        @Schema(description = "刷题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Long count;

    }

}
