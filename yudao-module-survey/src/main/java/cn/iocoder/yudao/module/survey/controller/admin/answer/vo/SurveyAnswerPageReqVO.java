package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterLogicEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 答卷分页 Request VO")
@Data
public class SurveyAnswerPageReqVO extends PageParam {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "状态，参见 SurveyAnswerStatusEnum 枚举", example = "1")
    @InEnum(value = SurveyAnswerStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举", example = "1")
    @InEnum(value = SurveyAnswerAuditStatusEnum.class, message = "审核状态必须是 {value}")
    private Integer auditStatus;

    @Schema(description = "是否已核销", example = "true")
    private Boolean checkedIn;

    @Schema(description = "核销码，忽略首尾空格与大小写", example = "CK8H3M9QWX")
    private String checkInCode;

    @Schema(description = "渠道码；匿名问卷不按渠道筛选", example = "default")
    private String channelCode;

    @Schema(description = "提交时间；匿名问卷按天取整")
    @Size(min = 2, max = 2, message = "提交时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] endTime;

    @Schema(description = "按题目筛选，JSON 数组，最多 5 个；只查有效答卷",
            example = "[{\"questionKey\":\"q_1\",\"operator\":\"eq\",\"value\":\"q_1_o1\"}]")
    @Size(max = 4000, message = "筛选条件过长")
    private String filters;

    @Schema(description = "题目条件之间的关系，参见 SurveyAnswerFilterLogicEnum 枚举；为空时须满足全部条件", example = "and")
    @InEnum(value = SurveyAnswerFilterLogicEnum.class, message = "条件关系必须是 {value}")
    private String filterLogic;

}
