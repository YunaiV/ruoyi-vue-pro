package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 会话消息 Response VO")
@Data
public class AiSessionMessageRespVO {

    @Schema(description = "编号；助手消息的编号同时作为续传的结果流标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long sessionId;

<<<<<<< HEAD
    @Schema(description = "角色", requiredMode = Schema.RequiredMode.REQUIRED, example = "assistant")
=======
    @Schema(description = "角色，参见 AiSessionMessageRoleEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "assistant")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
    private String role;

    @Schema(description = "内容分块：正文（text）、思考（reasoning）、工具调用（tool）", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<AiSessionMessageDO.Part> parts;

    @Schema(description = "生成状态，参见 AiSessionMessageStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "实际使用的模型编号", example = "1")
    private Long modelId;

    @Schema(description = "实际使用的模型标识", example = "deepseek-chat")
    private String model;

    @Schema(description = "请求编号，对应请求日志", example = "7b1f3c0e6d5a4c1e8f")
    private String requestId;

    @Schema(description = "输入 Token 数", example = "100")
    private Long inputTokens;

    @Schema(description = "输出 Token 数", example = "200")
    private Long outputTokens;

    @Schema(description = "合计 Token 数", example = "300")
    private Long totalTokens;

    @Schema(description = "附件，仅用户消息")
    private List<Attachment> attachments;

    @Schema(description = "引用的知识库分块")
    private List<AiToolContext.ChunkRef> chunks;

    @Schema(description = "联网搜索的来源网页")
    private List<AiWebSearchResponse.WebPage> webSearchPages;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - AI 会话消息附件")
    @Data
    @Accessors(chain = true)
    public static class Attachment {

        @Schema(description = "文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "report.pdf")
        private String name;

        @Schema(description = "访问地址", example = "https://example.com/report.pdf")
        private String url;

    }

}
