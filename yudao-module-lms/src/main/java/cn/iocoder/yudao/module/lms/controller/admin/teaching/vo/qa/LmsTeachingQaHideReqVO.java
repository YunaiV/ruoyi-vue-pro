package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 答疑隐藏与恢复 Request VO")
@Data
public class LmsTeachingQaHideReqVO {

    @Schema(description = "答疑编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答疑编号不能为空")
    private Long id;

    @Schema(description = "是否隐藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否隐藏不能为空")
    private Boolean hidden;

    @Schema(description = "隐藏原因，隐藏时必填", example = "内容违规")
    @Size(max = 200, message = "隐藏原因长度不能超过 200 个字符")
    private String reason;

}
