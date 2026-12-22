package cn.iocoder.yudao.module.ai.controller.admin.sandbox.vo.config;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 沙箱配置分页 Request VO")
@Data
public class AiSandboxConfigPageReqVO extends PageParam {

    @Schema(description = "配置名称，模糊匹配", example = "Python 沙箱")
    private String name;

    @Schema(description = "执行后端，参见 AiSandboxBackendTypeEnum 枚举", example = "2")
    @InEnum(AiSandboxBackendTypeEnum.class)
    private Integer backendType;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
