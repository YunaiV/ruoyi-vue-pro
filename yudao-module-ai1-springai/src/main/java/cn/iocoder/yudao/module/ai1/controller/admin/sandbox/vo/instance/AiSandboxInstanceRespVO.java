package cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.instance;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 沙箱实例 Response VO")
@Data
public class AiSandboxInstanceRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "沙箱配置编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long sandboxConfigId;

    @Schema(description = "容器编号；已回收时为空", example = "3f2a…")
    private String containerId;

    @Schema(description = "工作目录（宿主侧快照，挂载为 /workspace）；目录清理后为空", example = "/data/ai1-sandbox/1/1024")
    private String workspacePath;

    @Schema(description = "是否共享实例：同一用户、同一 Agent 的会话复用，各用会话子目录", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean shared;

    @Schema(description = "状态，参见 AiSandboxInstanceStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer status;

    @Schema(description = "最后活跃时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime lastActiveTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "关联的未删除会话")
    private List<Session> sessions;

    @Schema(description = "会话用户编号", example = "1")
    private Long userId;

    @Schema(description = "会话用户昵称", example = "芋艿")
    private String userNickname;

    @Schema(description = "Agent 编号", example = "1")
    private Long agentId;

    @Schema(description = "Agent 名称", example = "数据分析")
    private String agentName;

    @Schema(description = "关联的会话")
    @Data
    public static class Session {

        @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
        private Long id;

        @Schema(description = "会话标题", example = "数据清洗")
        private String title;

    }

}
