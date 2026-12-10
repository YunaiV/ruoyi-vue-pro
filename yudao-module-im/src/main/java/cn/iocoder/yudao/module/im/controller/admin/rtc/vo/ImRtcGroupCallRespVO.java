package cn.iocoder.yudao.module.im.controller.admin.rtc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Set;

@Schema(description = "管理后台 - 群活跃通话 Response VO；不含 token")
@Data
public class ImRtcGroupCallRespVO {

    @Schema(description = "业务通话编号", example = "f47ac10b58cc4372a567")
    private String room;

    @Schema(description = "群编号", example = "2048")
    private Long groupId;

    @Schema(description = "媒体类型，参见 ImRtcCallMediaTypeEnum 枚举", example = "1")
    private Integer mediaType;

    @Schema(description = "发起人编号", example = "1024")
    private Long inviterId;

    @Schema(description = "已加入房间的用户编号集合")
    private Set<Long> joinedUserIds;

    @Schema(description = "响铃中的被邀请人编号集合")
    private Set<Long> inviteeIds;

}
