package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 考场基础 Request VO")
@Data
public class ExamPortalAnswerBaseReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "会话令牌，进入考场时返回", example = "b2f1")
    @Size(max = 64, message = "会话令牌长度不能超过 64 个字符")
    private String sessionToken;

}
