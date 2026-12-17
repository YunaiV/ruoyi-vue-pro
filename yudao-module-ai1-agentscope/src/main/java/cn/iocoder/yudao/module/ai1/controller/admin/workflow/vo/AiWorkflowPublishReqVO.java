package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 工作流发布 Request VO")
@Data
public class AiWorkflowPublishReqVO {

    @Schema(description = "工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    @NotNull(message = "工作流编号不能为空")
    private Long id;

    @Schema(description = "发布说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "新增退款金额校验")
    @NotEmpty(message = "发布说明不能为空")
    @Size(max = 512, message = "发布说明不能超过 512 个字符")
    private String remark;

}
