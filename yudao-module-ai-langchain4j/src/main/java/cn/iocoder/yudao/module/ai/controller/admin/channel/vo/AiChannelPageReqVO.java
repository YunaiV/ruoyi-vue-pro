package cn.iocoder.yudao.module.ai.controller.admin.channel.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai.enums.channel.AiChannelTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 消息渠道分页 Request VO")
@Data
public class AiChannelPageReqVO extends PageParam {

    @Schema(description = "渠道名称，模糊匹配", example = "研发群机器人")
    private String name;

    @Schema(description = "渠道类型，参见 AiChannelTypeEnum 枚举", example = "2")
    @InEnum(AiChannelTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "所属用户编号；我的渠道由服务端填充", example = "1")
    private Long userId;

}
