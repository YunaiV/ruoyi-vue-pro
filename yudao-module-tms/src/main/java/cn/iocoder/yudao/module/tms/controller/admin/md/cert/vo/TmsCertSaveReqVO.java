package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 运力证照新增/修改 Request VO")
@Data
public class TmsCertSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "归属，参见 TmsCertOwnerTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "归属不能为空")
    @InEnum(TmsCertOwnerTypeEnum.class)
    private Integer ownerType;

    @Schema(description = "归属对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "归属对象编号不能为空")
    private Long ownerId;

    @Schema(description = "类型，参见 TmsCertTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "11")
    @NotNull(message = "类型不能为空")
    @InEnum(TmsCertTypeEnum.class)
    private Integer certificateType;

    @Schema(description = "证号或保单号", example = "NO202612240001")
    @Size(max = 64, message = "证号或保单号长度不能超过 64 个字符")
    private String certificateNo;

    @Schema(description = "发证机关或保险公司", example = "发证机关或保险公司")
    @Size(max = 128, message = "发证机关或保险公司长度不能超过 128 个字符")
    private String issuer;

    @Schema(description = "生效日期", example = "2026-12-25")
    private LocalDate startDate;

    @Schema(description = "到期日期，为空表示长期有效", example = "2026-12-25")
    private LocalDate expireDate;

    @Schema(description = "附件地址，最多6张")
    @Size(max = 6, message = "附件最多 6 张")
    private List<String> fileUrls;

    @AssertTrue(message = "证照类型与归属对象不匹配")
    @JsonIgnore
    public boolean isCertTypeMatchOwnerType() {
        TmsCertTypeEnum type = TmsCertTypeEnum.valueOfType(certificateType);
        return type == null || ownerType == null || type.getOwnerType().getType().equals(ownerType);
    }

    @AssertTrue(message = "生效日期不能晚于到期日期")
    @JsonIgnore
    public boolean isDateValid() {
        return startDate == null || expireDate == null || !startDate.isAfter(expireDate);
    }

}
