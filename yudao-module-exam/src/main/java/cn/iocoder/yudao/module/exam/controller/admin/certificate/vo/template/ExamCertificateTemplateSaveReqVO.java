package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 证书模板新增/修改 Request VO")
@Data
public class ExamCertificateTemplateSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全结业证")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 64, message = "模板名称长度不能超过 64 个字符")
    private String name;

    @Schema(description = "发证机构", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道科技")
    @NotBlank(message = "发证机构不能为空")
    @Size(max = 128, message = "发证机构长度不能超过 128 个字符")
    private String organizationName;

    @Schema(description = "底图标识，参见 ExamCertificateBackgroundEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "background-1")
    @NotNull(message = "底图不能为空")
    @InEnum(ExamCertificateBackgroundEnum.class)
    private String backgroundKey;

    @Schema(description = "视觉印章地址；只用于装饰，不具备电子签章法律效力", example = "https://www.iocoder.cn/seal.png")
    @Size(max = 512, message = "印章地址长度不能超过 512 个字符")
    private String sealUrl;

    @Schema(description = "证书编号前缀", requiredMode = Schema.RequiredMode.REQUIRED, example = "SAFE")
    @NotNull(message = "证书编号前缀不能为空")
    @Pattern(regexp = "[A-Z0-9]{2,12}", message = "证书编号前缀必须是 2 到 12 位的大写字母、数字")
    private String noPrefix;

    @Schema(description = "有效天数；0 表示永久有效", requiredMode = Schema.RequiredMode.REQUIRED, example = "365")
    @NotNull(message = "有效天数不能为空")
    @Min(value = 0, message = "有效天数不能小于 0")
    @Max(value = 3650, message = "有效天数不能大于 3650")
    private Integer validDays;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "备注", example = "用于安全考核")
    @Size(max = 255, message = "备注长度不能超过 255 个字符")
    private String remark;

}
