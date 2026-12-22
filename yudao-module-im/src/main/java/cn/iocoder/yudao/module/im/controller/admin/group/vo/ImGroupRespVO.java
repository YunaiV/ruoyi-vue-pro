package cn.iocoder.yudao.module.im.controller.admin.group.vo;

import cn.iocoder.yudao.module.im.controller.admin.message.vo.group.ImGroupMessageRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 群 Response VO")
@Data
public class ImGroupRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1003")
    private Long id;

    @Schema(description = "群名称", example = "芋艿")
    private String name;

    @Schema(description = "群主用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "31460")
    private Long ownerUserId;

    @Schema(description = "群头像", example = "https://www.iocoder.cn/1.png")
    private String avatar;

    @Schema(description = "群公告", example = "欢迎加入")
    private String notice;

    @Schema(description = "是否封禁", example = "false")
    private Boolean banned;

    @Schema(description = "是否全群禁言", example = "false")
    private Boolean mutedAll;

    @Schema(description = "进群是否需群主 / 管理员审批", example = "false")
    private Boolean joinApproval;

    @Schema(description = "封禁时间")
    private LocalDateTime bannedTime;

    @Schema(description = "群状态，参见 CommonStatusEnum 枚举（0 正常 / 1 已解散）", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "解散时间")
    private LocalDateTime dissolvedTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "当前登录用户在该群的成员状态，参见 CommonStatusEnum 枚举（0 在群 / 1 已退群）", example = "0")
    private Integer joinStatus;

    @Schema(description = "当前登录用户对该群的备注", example = "技术交流群")
    private String groupRemark;

    @Schema(description = "当前登录用户是否免打扰", example = "false")
    private Boolean silent;

    @Schema(description = "群置顶消息列表，按 pin 顺序（最先置顶的在前）；非该群有效成员时为空")
    private List<ImGroupMessageRespVO> pinnedMessages;

}
