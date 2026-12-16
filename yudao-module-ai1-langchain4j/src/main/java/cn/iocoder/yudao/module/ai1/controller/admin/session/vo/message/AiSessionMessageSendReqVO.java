package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 会话消息发送 Request VO")
@Data
public class AiSessionMessageSendReqVO {

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "会话编号不能为空")
    private Long sessionId;

    @Schema(description = "提问内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "三体舰队还有多久到达地球？")
    @NotBlank(message = "请输入内容")
    @Size(max = 20000, message = "提问内容不能超过 20000 个字符")
    private String content;

    @Schema(description = "本轮是否提供联网搜索，默认关闭", example = "false")
    private Boolean webSearch;

    @Schema(description = "附件地址数组")
    @Size(max = 10, message = "附件不能超过 10 个")
    private List<String> attachmentUrls;

    @Schema(description = "本轮思考档位，为空时使用模型默认档位", example = "medium")
    @Size(max = 128, message = "思考档位长度不能超过 128 个字符")
    private String reasoningLevel;

}
