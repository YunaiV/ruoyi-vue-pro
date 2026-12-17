package cn.iocoder.yudao.module.ai1.controller.admin.channel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - AI 消息渠道检测连接 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiChannelCheckRespVO {

    @Schema(description = "是否连通", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean success;

    @Schema(description = "检测信息", requiredMode = Schema.RequiredMode.REQUIRED, example = "errcode 0 · ok")
    private String message;

}
