package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划讨论主题分页 Request VO")
@Data
public class LmsPlanDiscussionPageReqVO extends PageParam {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "关键词，模糊匹配标题或内容", example = "心得")
    private String keyword;

    @Schema(description = "是否隐藏；学员端固定只查询未隐藏的主题", example = "false")
    private Boolean hidden;

}
