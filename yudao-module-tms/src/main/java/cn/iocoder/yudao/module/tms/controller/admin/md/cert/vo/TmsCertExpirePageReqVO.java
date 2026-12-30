package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 证照到期预警分页 Request VO")
@Data
public class TmsCertExpirePageReqVO extends PageParam {

    @Schema(description = "归属，参见 TmsCertOwnerTypeEnum 枚举", example = "1")
    @InEnum(TmsCertOwnerTypeEnum.class)
    private Integer ownerType;

    @Schema(description = "类型，参见 TmsCertTypeEnum 枚举", example = "11")
    @InEnum(TmsCertTypeEnum.class)
    private Integer certificateType;

    @Schema(description = "证照状态，参见 TmsCertStateEnum 枚举", example = "20")
    @InEnum(TmsCertStateEnum.class)
    private Integer state;

    @Schema(description = "是否包含已停用对象", example = "false")
    private Boolean includeDisabled;

}
