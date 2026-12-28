package cn.iocoder.yudao.module.exam.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 考试首页趋势 Response VO")
@Data
public class ExamHomeTrendRespVO {

    @Schema(description = "日期，格式为 yyyy-MM-dd", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-24")
    private String date;

    @Schema(description = "参考人次，按交卷时间统计", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
    private Long submitCount;

    @Schema(description = "已出分的人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
    private Long finishedCount;

    @Schema(description = "及格率，单位：%；当天没有出分时为空，和 0% 区分", example = "92.86")
    private BigDecimal passRate;

}
