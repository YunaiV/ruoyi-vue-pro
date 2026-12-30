package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 运力证照列表 Request VO")
@Data
public class TmsCertListReqVO {

    @Schema(description = "归属，参见 TmsCertOwnerTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "归属不能为空")
    @InEnum(TmsCertOwnerTypeEnum.class)
    private Integer ownerType;

    @Schema(description = "归属对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "归属对象编号不能为空")
    private Long ownerId;

}
