package cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 沙箱配置 Response VO")
@Data
public class AiSandboxConfigRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "配置名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "Python 沙箱")
    private String name;

    @Schema(description = "执行后端，参见 AiSandboxBackendTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer backendType;

    @Schema(description = "后端参数：密码、私钥只在详情中返回给有修改权限的用户")
    private AiSandboxConfigSaveReqVO.BackendConfig backendConfig;

    @Schema(description = "工作目录根", example = "/data/ai1-sandbox")
    private String workspaceRoot;

    @Schema(description = "闲置回收时间，单位：秒", example = "1200")
    private Integer idleTimeoutSeconds;

    @Schema(description = "是否跨会话复用容器", example = "false")
    private Boolean reuseEnabled;

    @Schema(description = "允许使用的用户编号", example = "[1, 2]")
    private List<Long> userIds;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "是否提供命令执行工具", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean shellEnabled;

    @Schema(description = "是否提供文件读取工具", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean readEnabled;

    @Schema(description = "是否提供文件写入工具", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean writeEnabled;

    @Schema(description = "允许执行的命令名；为空表示不限制", example = "[\"python3\", \"ls\"]")
    private List<String> allowedShellCommands;

    @Schema(description = "绑定的 Agent 名称")
    private List<String> agentNames;

    @Schema(description = "未回收的容器数量", example = "2")
    private Long activeInstanceCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
