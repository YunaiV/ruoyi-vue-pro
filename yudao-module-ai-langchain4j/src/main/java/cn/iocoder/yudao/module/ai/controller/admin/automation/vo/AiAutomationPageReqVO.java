package cn.iocoder.yudao.module.ai.controller.admin.automation.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationTargetTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 定时任务分页 Request VO")
@Data
public class AiAutomationPageReqVO extends PageParam {

    @Schema(description = "任务名称，模糊匹配", example = "每日 SQL 巡检")
    private String name;

    @Schema(description = "目标类型，参见 AiAutomationTargetTypeEnum 枚举", example = "1")
    @InEnum(AiAutomationTargetTypeEnum.class)
    private Integer targetType;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "所属用户编号；由服务端填充", example = "1")
    private Long userId;

}
