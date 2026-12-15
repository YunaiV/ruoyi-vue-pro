package cn.iocoder.yudao.module.ai1.controller.admin.channel.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.channel.AiChannelTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - AI 消息渠道新增/修改 Request VO")
@Data
public class AiChannelSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "渠道名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "研发群机器人")
    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 100, message = "渠道名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "渠道类型；创建后不能修改，参见 AiChannelTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "渠道类型不能为空")
    @InEnum(AiChannelTypeEnum.class)
    private Integer type;

    // TODO @AI:file config 是这样的么？
    @Schema(description = "凭证配置，整体提交；由服务端按渠道类型解析", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "凭证配置不能为空")
    private Map<String, Object> config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "备注", example = "每日 SQL 巡检结果推送到研发群")
    @Size(max = 255, message = "备注长度不能超过 255 个字符")
    private String remark;

}
