package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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

    @Schema(description = "模型列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "模型列表不能为空")
    @Size(max = 200, message = "单次最多导入 200 个模型")
    @Valid
    private List<Model> models;

    /**
     * 导入的模型：模型标识、上下文窗口与输出 Token 上限
     *
     * @author 芋道源码
     */
    @Schema(description = "导入的模型")
    @Data
    public static class Model {

        @Schema(description = "模型标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek-v4-pro")
        @NotBlank(message = "模型标识不能为空")
        private String model;

        @Schema(description = "上下文窗口 Token 数", requiredMode = Schema.RequiredMode.REQUIRED, example = "128000")
        @NotNull(message = "上下文窗口 Token 数不能为空")
        @Min(value = 1, message = "上下文窗口 Token 数必须大于 0")
        private Integer contextTokens;

        @Schema(description = "输出 Token 上限", requiredMode = Schema.RequiredMode.REQUIRED, example = "16384")
        @NotNull(message = "输出 Token 上限不能为空")
        @Min(value = 1, message = "输出 Token 上限必须大于 0")
        private Integer maxOutputTokens;

    }

}
