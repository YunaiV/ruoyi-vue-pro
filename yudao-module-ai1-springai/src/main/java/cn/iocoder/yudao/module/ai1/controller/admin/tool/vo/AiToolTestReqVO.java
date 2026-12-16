package cn.iocoder.yudao.module.ai1.controller.admin.tool.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 工具试运行 Request VO")
@Data
public class AiToolTestReqVO {

    @Schema(description = "工具编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "工具编号不能为空")
    private Long id;

    @Schema(description = "入参，JSON 对象；为空时按 {} 执行", example = "{\"orderNo\":\"A001\"}")
    @Size(max = 20000, message = "入参长度不能超过 20000 个字符")
    private String arguments;

}
