package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 会话工作空间 Response VO")
@Data
public class AiSessionWorkspaceRespVO {

    @Schema(description = "会话是否已有工作目录：会话还没有使用过沙箱时为 false，上传文件时创建", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean available;

    @Schema(description = "是否可以上传：智能体开启了代码沙箱，且不是子 Agent 的会话", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean writable;

    @Schema(description = "不可用的原因；可用时为空", example = "工作区不可用：会话目录已清理")
    private String reason;

    @Schema(description = "执行后端，参见 AiSandboxBackendTypeEnum 枚举", example = "10")
    private Integer backendType;

    @Schema(description = "工具看到的会话工作目录", example = "/workspace")
    private String workingDirectory;

    @Schema(description = "文件与目录是否超出展示上限、只返回了一部分", example = "false")
    private Boolean truncated;

    @Schema(description = "文件与目录，按路径排序、目录在前；路径相对会话工作目录")
    private List<File> files;

    @Schema(description = "文件或目录")
    @Data
    public static class File {

        @Schema(description = "相对会话工作目录的路径，以 / 分隔", requiredMode = Schema.RequiredMode.REQUIRED, example = "output/report.md")
        private String path;

        @Schema(description = "是否目录", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean directory;

        @Schema(description = "文件大小，单位：字节；目录为空", example = "4096")
        private Long size;

        @Schema(description = "最后修改时间")
        private LocalDateTime updateTime;

    }

}
