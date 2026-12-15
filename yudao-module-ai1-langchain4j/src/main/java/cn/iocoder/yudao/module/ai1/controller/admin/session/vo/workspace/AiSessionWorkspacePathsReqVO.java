package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

// TODO @AI：PathList？会不会更合理？
@Schema(description = "管理后台 - AI 会话工作空间按路径操作 Request VO")
@Data
public class AiSessionWorkspacePathsReqVO {

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "会话编号不能为空")
    private Long sessionId;

    @Schema(description = "相对会话工作目录的路径；打包下载时为空表示全部", example = "[\"output/report.md\"]")
    @Size(max = 500, message = "路径不能超过 500 个")
    private List<@NotBlank(message = "路径不能为空") @Size(max = 1000, message = "路径不能超过 1000 个字符") String> paths;

}
