package cn.iocoder.yudao.module.survey.controller.admin.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 公开查询答卷详情 Request VO")
@Data
public class SurveyPublicQueryAnswerReqVO extends SurveyPublicQueryReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

}
