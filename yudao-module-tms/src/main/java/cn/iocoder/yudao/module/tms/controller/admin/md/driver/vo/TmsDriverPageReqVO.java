package cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsDriverAccountStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 司机分页 Request VO")
@Data
public class TmsDriverPageReqVO extends PageParam {

    @Schema(description = "姓名", example = "华东特种钢材")
    private String name;

    @Schema(description = "手机号", example = "15601691300")
    private String mobile;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举", example = "1")
    @InEnum(TmsOwnershipTypeEnum.class)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "准驾车型，字典 tms_license_type", example = "准驾车型")
    private String licenseType;

    @Schema(description = "账号状态，参见 TmsDriverAccountStateEnum 枚举", example = "1")
    @InEnum(TmsDriverAccountStateEnum.class)
    private Integer accountState;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
