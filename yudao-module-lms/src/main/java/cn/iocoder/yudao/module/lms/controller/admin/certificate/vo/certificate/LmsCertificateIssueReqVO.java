package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateSourceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 证书补发 Request VO")
@Data
public class LmsCertificateIssueReqVO {

    @Schema(description = "来源类型，参见 LmsCertificateSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "来源类型不能为空")
    @InEnum(value = LmsCertificateSourceTypeEnum.class, message = "来源类型必须是 {value}")
    private Integer sourceType;

    @Schema(description = "来源编号：课程证书为选课编号，计划证书为计划学员编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "来源编号不能为空")
    private Long sourceId;

}
