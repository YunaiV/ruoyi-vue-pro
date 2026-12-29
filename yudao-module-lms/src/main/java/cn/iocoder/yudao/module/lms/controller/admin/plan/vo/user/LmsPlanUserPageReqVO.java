package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 培训计划学员分页 Request VO")
@Data
public class LmsPlanUserPageReqVO extends PageParam {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "学员状态，参见 LmsPlanUserStatusEnum 枚举", example = "1")
    @InEnum(value = LmsPlanUserStatusEnum.class, message = "学员状态必须是 {value}")
    private Integer status;

}
