package cn.iocoder.yudao.module.ai1.controller.admin.session.vo.session;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 我的会话修改 Request VO：字段为空时不修改")
@Data
public class AiSessionUpdateMyReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "标题", example = "三体舰队的航速")
    @Size(max = 50, message = "标题长度不能超过 50 个字符")
    private String title;

    @Schema(description = "是否置顶", example = "true")
    private Boolean pinned;

}
