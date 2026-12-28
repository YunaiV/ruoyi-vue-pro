package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 培训计划复制 Request VO")
@Data
public class LmsPlanCopyReqVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long id;

    @Schema(description = "新计划名称，为空时使用原名称加副本后缀", example = "新员工入职培训（二期）")
    @Size(max = 100, message = "新计划名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "新计划开始时间，为空时使用原时间")
    private LocalDateTime startTime;

    @Schema(description = "新计划结束时间，为空时按原时长推算")
    private LocalDateTime endTime;

}
