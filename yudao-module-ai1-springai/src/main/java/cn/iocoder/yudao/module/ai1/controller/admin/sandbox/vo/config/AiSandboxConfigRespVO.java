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

    @Schema(description = "执行后端", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer backendType;

    @Schema(description = "后端参数：不含密码、私钥")
    private BackendConfig backendConfig;

    @Schema(description = "工作目录根", example = "/data/ai1-sandbox")
    private String workspaceRoot;

    @Schema(description = "闲置回收时间，单位：秒", example = "1200")
    private Integer idleTimeoutSeconds;

    @Schema(description = "是否跨会话复用容器", example = "false")
    private Boolean reuseEnabled;

    @Schema(description = "允许使用的用户编号", example = "[1, 2]")
    private List<Long> userIds;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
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

    // TODO @AI：这个是不是可以直接使用 SaveReqVO 里？
    @Schema(description = "后端参数：密码、私钥只写不回显，这里不定义")
    @Data
    public static class BackendConfig {

        @Schema(description = "容器镜像", example = "python:3.12-slim")
        private String image;

        @Schema(description = "CPU 上限", example = "1")
        private Double cpus;

        @Schema(description = "内存上限，单位：MB", example = "1024")
        private Integer memoryMb;

        @Schema(description = "进程数上限", example = "256")
        private Integer pidsLimit;

        @Schema(description = "是否允许外网", example = "false")
        private Boolean networkEnabled;

        @Schema(description = "远程主机", example = "192.168.1.10")
        private String host;

        @Schema(description = "SSH 端口", example = "22")
        private Integer port;

        @Schema(description = "登录用户名", example = "ai1")
        private String username;

        @Schema(description = "认证方式，参见 AiSandboxSshAuthTypeEnum 枚举", example = "privateKey")
        private String authType;

        @Schema(description = "主机公钥指纹", example = "SHA256:nThbg6kXUpJWGl7E1IGOCspRomTxdCARLviKw6E5SY8")
        private String hostKeyFingerprint;

    }

}
