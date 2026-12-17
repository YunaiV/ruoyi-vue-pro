package cn.iocoder.yudao.module.ai1.controller.admin.channel.vo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.channel.config.AiChannelConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 消息渠道 Response VO")
@Data
public class AiChannelRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "渠道名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "研发群机器人")
    private String name;

    @Schema(description = "渠道类型，参见 AiChannelTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer type;

    @Schema(description = "凭证配置；只有【我的】渠道详情返回")
    private AiChannelConfig config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "所属用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "所属用户昵称；只有控制台查询返回", example = "芋道源码")
    private String userNickname;

    @Schema(description = "备注", example = "每日 SQL 巡检结果推送到研发群")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
