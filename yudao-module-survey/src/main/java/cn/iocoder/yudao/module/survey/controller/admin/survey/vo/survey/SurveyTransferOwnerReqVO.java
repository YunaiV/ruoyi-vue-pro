package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷负责人转交 Request VO")
@Data
public class SurveyTransferOwnerReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long id;

    @Schema(description = "新负责人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "新负责人不能为空")
    private Long newOwnerId;

    @Schema(description = "是否将原负责人保留为协作者", example = "true")
    private Boolean keepCollaborator;

}
