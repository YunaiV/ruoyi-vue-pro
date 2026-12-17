package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 会话消息确认工具调用 Request VO")
@Data
public class AiSessionMessageToolConfirmReqVO {

    @Schema(description = "工具调用所在的助手消息编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "助手消息编号不能为空")
    private Long messageId;

    @Schema(description = "待确认的 tool 分块编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "p3")
    @NotBlank(message = "分块编号不能为空")
    @Size(max = 32, message = "分块编号不能超过 32 个字符")
    private String partId;

    @Schema(description = "是否允许执行：true 允许，false 拒绝", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否允许不能为空")
    private Boolean approved;

}
