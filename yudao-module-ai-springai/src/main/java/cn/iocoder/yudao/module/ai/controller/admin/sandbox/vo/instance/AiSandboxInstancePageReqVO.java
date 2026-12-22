package cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.instance;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxInstanceStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 沙箱实例分页 Request VO")
@Data
public class AiSandboxInstancePageReqVO extends PageParam {

    @Schema(description = "沙箱配置编号，为空时查询全部配置", example = "1024")
    private Long sandboxConfigId;

    @Schema(description = "状态，参见 AiSandboxInstanceStatusEnum 枚举", example = "2")
    @InEnum(AiSandboxInstanceStatusEnum.class)
    private Integer status;

}
