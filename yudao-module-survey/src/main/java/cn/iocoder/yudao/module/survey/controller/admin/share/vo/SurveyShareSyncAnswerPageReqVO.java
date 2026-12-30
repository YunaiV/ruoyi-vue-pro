package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "匿名访问 - 数据同步 API 的答卷分页 Request VO")
@Data
public class SurveyShareSyncAnswerPageReqVO extends PageParam {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    @NotBlank(message = "问卷短码不能为空")
    private String code;

    @Schema(description = "提交时间的开始，包含；匿名问卷按天取整")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime startTime;

    @Schema(description = "提交时间的结束，包含；匿名问卷按天取整")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime endTime;

}
