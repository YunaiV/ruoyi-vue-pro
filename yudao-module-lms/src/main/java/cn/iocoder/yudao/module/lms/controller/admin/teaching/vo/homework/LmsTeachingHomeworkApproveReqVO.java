package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 作业批改通过 Request VO")
@Data
public class LmsTeachingHomeworkApproveReqVO {

    @Schema(description = "作业记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "作业记录编号不能为空")
    private Long id;

    @Schema(description = "得分", example = "90")
    @Min(value = 0, message = "得分不能小于 0")
    @Max(value = 100, message = "得分不能大于 100")
    private Integer score;

    @Schema(description = "批改评语", example = "完成得很好")
    @Size(max = 1000, message = "批改评语长度不能超过 1000 个字符")
    private String comment;

    @Schema(description = "学员最近提交时间，用于防并发盲批")
    private LocalDateTime submitTime;

}
