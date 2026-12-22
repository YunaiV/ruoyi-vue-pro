package cn.iocoder.yudao.module.ai.controller.admin.hook.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI Hook 分页 Request VO")
@Data
public class AiHookPageReqVO extends PageParam {

    @Schema(description = "Hook 名称，模糊匹配", example = "订单金额脱敏")
    private String name;

    @Schema(description = "Hook 类型，参见 AiScriptTypeEnum 枚举，只有 1 内置、2 Groovy", example = "2")
    @InEnum(AiScriptTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
