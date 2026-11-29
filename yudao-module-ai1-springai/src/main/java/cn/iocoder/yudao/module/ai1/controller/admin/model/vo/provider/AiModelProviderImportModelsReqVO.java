package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 模型供应商导入远程模型 Request VO")
@Data
public class AiModelProviderImportModelsReqVO {

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "供应商编号不能为空")
    private Long providerId;

    @Schema(description = "模型标识列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"gpt-4o\"]")
    @NotEmpty(message = "模型标识列表不能为空")
    @Size(max = 200, message = "单次最多导入 200 个模型")
    private List<String> models;

}
