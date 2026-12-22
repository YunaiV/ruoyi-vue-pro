package cn.iocoder.yudao.module.ai.controller.admin.model.vo.model;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;

@Schema(description = "管理后台 - AI 模型分页 Request VO")
@Data
public class AiModelPageReqVO extends PageParam {

    @Schema(description = "模型名字", example = "DeepSeek V4 Pro")
    private String name;

    @Schema(description = "模型标识", example = "gpt-3.5-turbo-0125")
    private String model;

    @Schema(description = "模型平台，参见 AiPlatformEnum 枚举", example = "OPENAI")
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "模型供应商编号", example = "1024")
    private Long providerId;

    @Schema(description = "模型类型，参见 AiModelTypeEnum 枚举", example = "1")
    @InEnum(AiModelTypeEnum.class)
    private Integer type;

}