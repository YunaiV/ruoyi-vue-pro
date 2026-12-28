package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 答疑置顶 Request VO")
@Data
public class LmsTeachingQaManageReqVO {

    @Schema(description = "提问编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "提问编号不能为空")
    private Long id;

    @Schema(description = "是否置顶", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否置顶不能为空")
    private Boolean top;

}
