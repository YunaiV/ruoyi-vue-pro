package cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 司机新增/修改 Request VO")
@Data
public class TmsDriverSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "姓名不能为空")
    @Size(max = 64, message = "姓名长度不能超过 64 个字符")
    private String name;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "手机号不能为空")
    @Size(max = 20, message = "手机号长度不能超过 20 个字符")
    private String mobile;

    @Schema(description = "身份证号", example = "NO202612240001")
    @Size(max = 32, message = "身份证号长度不能超过 32 个字符")
    private String idCardNo;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "归属不能为空")
    @InEnum(TmsOwnershipTypeEnum.class)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "准驾车型，字典 tms_license_type", requiredMode = Schema.RequiredMode.REQUIRED, example = "准驾车型")
    @NotBlank(message = "准驾车型不能为空")
    @Size(max = 16, message = "准驾车型长度不能超过 16 个字符")
    private String licenseType;

    @Schema(description = "默认主车编号", example = "1024")
    private Long defaultVehicleId;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @AssertTrue(message = "外协时，需要选择承运商")
    @JsonIgnore
    public boolean isCarrierIdValid() {
        return ObjUtil.notEqual(ownershipType, TmsOwnershipTypeEnum.OUTSOURCE.getType()) || carrierId != null;
    }

}
