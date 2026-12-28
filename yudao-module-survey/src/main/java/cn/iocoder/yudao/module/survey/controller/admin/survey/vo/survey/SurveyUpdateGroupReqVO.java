package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷移动分组 Request VO")
@Data
public class SurveyUpdateGroupReqVO {

    @Schema(description = "问卷编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "问卷编号不能为空")
    @Size(max = 200, message = "单次最多移动 200 份问卷")
    private List<Long> ids;

    @Schema(description = "分组编号，为空表示未分组", example = "1024")
    private Long groupId;

}
