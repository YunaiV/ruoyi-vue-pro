package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 我的计划分页 Request VO")
@Data
public class LmsPortalPlanPageReqVO extends PageParam {

    @Schema(description = "学员状态，参见 LmsPlanUserStatusEnum 枚举", example = "1")
    @InEnum(value = LmsPlanUserStatusEnum.class, message = "学员状态必须是 {value}")
    private Integer status;

}
