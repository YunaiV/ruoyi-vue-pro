package cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - AI 沙箱配置测试 Response VO")
@Data
@Accessors(chain = true)
public class AiSandboxConfigTestRespVO {

    @Schema(description = "是否通过", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean success;

    @Schema(description = "测试过程描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "工作目录可写；临时容器启动成功，/workspace 读写正常")
    private String message;

    @Schema(description = "Docker 服务端版本", example = "24.0.6")
    private String dockerVersion;

    @Schema(description = "测试耗时，单位：毫秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "1200")
    private Long elapsedMs;

}
