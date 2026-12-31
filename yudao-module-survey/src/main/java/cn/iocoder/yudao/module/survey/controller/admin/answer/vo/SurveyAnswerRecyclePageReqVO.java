package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 答卷回收站分页 Request VO")
@Data
public class SurveyAnswerRecyclePageReqVO extends PageParam {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "删除前的状态，参见 SurveyAnswerStatusEnum 枚举", example = "1")
    @InEnum(value = SurveyAnswerStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "提交时间；匿名问卷按天取整")
    @Size(min = 2, max = 2, message = "提交时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] endTime;

}
