package cn.iocoder.yudao.module.im.controller.admin.message.vo.channel;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "用户 APP - IM 频道消息拉取 Response VO")
@Data
public class ImChannelMessagePullRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "9001")
    private Long id;

    @Schema(description = "频道编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long channelId;

    @Schema(description = "素材编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long materialId;

    @Schema(description = "消息类型，参见 ImContentTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "125")
    private Integer type;

    @Schema(description = "消息内容；payload JSON 快照", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"materialId\":1024,\"channelId\":1,\"type\":1,\"title\":\"双十一活动来啦\","
                    + "\"coverUrl\":\"https://cdn.example.com/cover.png\",\"summary\":\"全场五折，戳详情看玩法\"}")
    private String content;

    @Schema(description = "当前用户回执 / 已读态；按会话读位置计算（已读 DONE，未读 PENDING），参见 ImMessageReceiptStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer receiptStatus;

    @Schema(description = "发送时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime sendTime;

}
