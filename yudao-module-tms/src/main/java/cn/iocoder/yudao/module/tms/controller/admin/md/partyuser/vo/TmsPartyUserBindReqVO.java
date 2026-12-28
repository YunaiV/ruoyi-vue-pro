package cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 协同账号绑定 Request VO")
@Data
public class TmsPartyUserBindReqVO {

    @Schema(description = "协同方，参见 TmsPartyTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "协同方不能为空")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "协同方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "协同方编号不能为空")
    private Long partyId;

    @Schema(description = "系统用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "系统用户编号不能为空")
    private Long userId;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
