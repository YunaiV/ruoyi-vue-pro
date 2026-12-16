package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 会话 Response VO")
@Data
public class AiSessionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Agent 编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long agentId;

    @Schema(description = "Agent 名称", example = "客服助手")
    private String agentName;

    @Schema(description = "Agent 头像", example = "https://www.iocoder.cn/1.png")
    private String agentAvatar;

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "用户昵称", example = "芋艿")
    private String userNickname;

    @Schema(description = "标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "新会话")
    private String title;

    @Schema(description = "是否置顶", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean pinned;

    @Schema(description = "置顶时间")
    private LocalDateTime pinnedTime;

    @Schema(description = "会话模型编号；为空时使用 Agent 的默认模型", example = "1")
    private Long modelId;

    @Schema(description = "实际使用的模型名称", example = "DeepSeek-V4-Pro")
    private String modelName;

    @Schema(description = "是否联网搜索", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean webSearch;

    @Schema(description = "思考档位；为空时使用模型默认档位", example = "medium")
    private String reasoningLevel;

    @Schema(description = "消息数，仅管理端分页返回", example = "12")
    private Long messageCount;

    @Schema(description = "沙箱配置编号；尚未初始化沙箱时为空", example = "1")
    private Long sandboxConfigId;

    @Schema(description = "沙箱实例编号；尚未初始化沙箱时为空", example = "1024")
    private Long sandboxInstanceId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间，即最近活跃时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
