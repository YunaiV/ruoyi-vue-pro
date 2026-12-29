package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;

@Schema(description = "管理后台 - 问卷预约时段批量生成 Request VO")
@Data
public class SurveyOptionQuotaCreateBookingListReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "预约题 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
    @NotEmpty(message = "题目不能为空")
    private String questionKey;

    @Schema(description = "开始日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-24")
    @NotNull(message = "开始日期不能为空")
    private LocalDate startDate;

    @Schema(description = "结束日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-31")
    @NotNull(message = "结束日期不能为空")
    private LocalDate endDate;

    @Schema(description = "星期，1 至 7 对应周一至周日", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2, 3]")
    @NotEmpty(message = "星期不能为空")
    private Set<@NotNull(message = "星期不能为空") @Min(value = 1, message = "星期不正确")
    @Max(value = 7, message = "星期不正确") Integer> weekdays;

    @Schema(description = "每日开始时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "09:00")
    @NotNull(message = "每日开始时间不能为空")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @Schema(description = "每日结束时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "18:00")
    @NotNull(message = "每日结束时间不能为空")
    @JsonFormat(pattern = "HH:mm")
    private LocalTime endTime;

    @Schema(description = "每个时段的分钟数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    @NotNull(message = "时段时长不能为空")
    @Min(value = 5, message = "时段时长不能小于 5 分钟")
    @Max(value = 720, message = "时段时长不能大于 720 分钟")
    private Integer intervalMinutes;

    @Schema(description = "时段之间的休息分钟数", example = "0")
    @Min(value = 0, message = "休息时长不能小于 0")
    @Max(value = 1440, message = "休息时长不能大于 1440 分钟")
    private Integer breakMinutes;

    @Schema(description = "每个时段的名额上限", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "名额上限不能为空")
    @Min(value = 0, message = "名额上限不能小于 0")
    @Max(value = 1000000, message = "名额上限不能大于 1000000")
    private Integer limitCount;

    @Schema(description = "是否更新已存在时段的上限", example = "false")
    private Boolean updateExisting;

    @AssertTrue(message = "结束日期不能早于开始日期")
    @JsonIgnore
    public boolean isDateValid() {
        return startDate == null || endDate == null || !endDate.isBefore(startDate);
    }

    @AssertTrue(message = "日期跨度不能超过 366 天")
    @JsonIgnore
    public boolean isDateRangeValid() {
        return startDate == null || endDate == null || ChronoUnit.DAYS.between(startDate, endDate) <= 366;
    }

    @AssertTrue(message = "每日结束时间必须晚于开始时间")
    @JsonIgnore
    public boolean isTimeValid() {
        return startTime == null || endTime == null || endTime.isAfter(startTime);
    }

}
