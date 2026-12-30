package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划公告置顶 Request VO")
@Data
public class LmsPlanNoticeUpdateTopReqVO {

    @Schema(description = "公告编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "公告编号不能为空")
    private Long id;

    @Schema(description = "是否置顶", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否置顶不能为空")
    private Boolean top;

}
