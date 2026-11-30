package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 会话消息回答提问 Request VO")
@Data
public class AiSessionMessageAnswerReqVO {

    @Schema(description = "提问所在的助手消息编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "助手消息编号不能为空")
    private Long messageId;

    @Schema(description = "提问的工具调用编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "call_abc123")
    @NotBlank(message = "工具调用编号不能为空")
    private String toolCallId;

    @Schema(description = "回答，与问题一一对应", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "回答不能为空")
    @Size(max = 10, message = "回答不能超过 10 个")
    @Valid
    private List<Answer> answers;

    @Schema(description = "续接时是否提供联网搜索，默认关闭", example = "false")
    private Boolean webSearch;

    @Schema(description = "续接时的思考档位，为空时使用模型默认档位", example = "medium")
    private String reasoningLevel;

    @Schema(description = "单题回答")
    @Data
    public static class Answer {

        @Schema(description = "选中的选项文字", example = "[\"方案 A\"]")
        @Size(max = 10, message = "选项不能超过 10 个")
        private List<String> options;

        @Schema(description = "自定义回答", example = "都可以")
        @Size(max = 1000, message = "自定义回答不能超过 1000 个字符")
        private String text;

    }

}
