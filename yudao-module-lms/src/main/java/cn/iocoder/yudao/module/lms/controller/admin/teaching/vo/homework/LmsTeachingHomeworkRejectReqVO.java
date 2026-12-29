package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 作业退回重交 Request VO")
@Data
public class LmsTeachingHomeworkRejectReqVO {

    @Schema(description = "作业记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "作业记录编号不能为空")
    private Long id;

    @Schema(description = "批改评语", requiredMode = Schema.RequiredMode.REQUIRED, example = "请补充截图")
    @NotBlank(message = "批改评语不能为空")
    @Size(max = 1000, message = "批改评语长度不能超过 1000 个字符")
    private String comment;

    @Schema(description = "学员最近提交时间，用于防并发盲批")
    private LocalDateTime submitTime;

}
