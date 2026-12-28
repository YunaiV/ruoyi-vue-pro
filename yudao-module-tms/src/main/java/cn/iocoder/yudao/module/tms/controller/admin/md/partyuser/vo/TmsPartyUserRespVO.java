package cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 协同账号绑定 Response VO")
@Data
public class TmsPartyUserRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "协同方，参见 TmsPartyTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer partyType;

    @Schema(description = "协同方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long partyId;

    @Schema(description = "系统用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long userId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "协同方名称", example = "华东特种钢材")
    private String partyName;

    @Schema(description = "登录账号", example = "shipper")
    private String username;

    @Schema(description = "用户昵称", example = "张会计")
    private String nickname;

    @Schema(description = "手机号", example = "15601691300")
    private String mobile;

    @Schema(description = "系统账号状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer userStatus;

}
