package cn.iocoder.yudao.module.im.controller.admin.rtc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Set;

@Schema(description = "管理后台 - 通话会话 Response VO；发起、加入、接听通话共用")
@Data
public class ImRtcCallRespVO {

    @Schema(description = "业务通话编号", example = "f47ac10b58cc4372a567")
    private String room;

    @Schema(description = "LiveKit Server WebSocket 地址；前端 connect 用", example = "ws://127.0.0.1:7880")
    private String livekitUrl;

    @Schema(description = "LiveKit 接入 Token；通话已结束时为空", example = "example-header.example-payload.example-signature")
    private String token;

    @Schema(description = "会话类型，参见 ImConversationTypeEnum 枚举", example = "1")
    private Integer conversationType;

    @Schema(description = "媒体类型，参见 ImRtcCallMediaTypeEnum 枚举", example = "1")
    private Integer mediaType;

    @Schema(description = "状态，参见 ImRtcCallStatusEnum 枚举", example = "10")
    private Integer status;

    @Schema(description = "结束原因，参见 ImRtcCallEndReasonEnum 枚举；仅 status=ENDED 时有值", example = "1")
    private Integer endReason;

    @Schema(description = "发起人编号", example = "1024")
    private Long inviterId;

    @Schema(description = "群编号；群通话才有", example = "2048")
    private Long groupId;

    @Schema(description = "响铃中的被邀请人编号集合")
    private Set<Long> inviteeIds;

    @Schema(description = "已加入房间的成员编号集合")
    private Set<Long> joinedUserIds;

}
