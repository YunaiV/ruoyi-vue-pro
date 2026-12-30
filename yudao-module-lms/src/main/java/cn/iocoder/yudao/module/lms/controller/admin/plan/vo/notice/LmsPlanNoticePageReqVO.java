package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划公告分页 Request VO")
@Data
public class LmsPlanNoticePageReqVO extends PageParam {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "公告标题，模糊匹配", example = "开班")
    private String title;

}
