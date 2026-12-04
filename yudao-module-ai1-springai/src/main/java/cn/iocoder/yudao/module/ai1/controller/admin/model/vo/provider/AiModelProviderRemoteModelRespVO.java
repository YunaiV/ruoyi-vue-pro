package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.provider;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 管理后台 - AI 模型供应商的远程模型 Response VO
 *
 * 上下文窗口、输出上限来自供应商模型列表的元数据，用于导入时预填，可手工更正；没有取到的为空
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI 模型供应商的远程模型 Response VO")
@Data
public class AiModelProviderRemoteModelRespVO {

    @Schema(description = "模型标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek-v4-pro")
    private String model;

    @Schema(description = "上下文窗口 Token 数", example = "128000")
    private Integer contextTokens;

    @Schema(description = "输出 Token 上限", example = "16384")
    private Integer maxOutputTokens;

}
