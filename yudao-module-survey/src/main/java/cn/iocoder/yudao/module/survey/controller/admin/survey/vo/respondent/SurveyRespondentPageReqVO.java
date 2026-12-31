package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentFillStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷填报对象分页 Request VO")
@Data
public class SurveyRespondentPageReqVO extends PageParam {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "对象类型，参见 SurveyRespondentTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "对象类型不能为空")
    @InEnum(SurveyRespondentTypeEnum.class)
    private Integer type;

    @Schema(description = "是否已填，匿名问卷不支持", example = "false")
    private Boolean filled;

    @Schema(description = "填写状态，参见 SurveyRespondentFillStatusEnum 枚举；匿名问卷不支持", example = "1")
    @InEnum(SurveyRespondentFillStatusEnum.class)
    private Integer fillStatus;

    @Schema(description = "关键字：员工昵称，或外部人员的姓名、邮箱、完整凭证", example = "张三")
    private String keyword;

}
