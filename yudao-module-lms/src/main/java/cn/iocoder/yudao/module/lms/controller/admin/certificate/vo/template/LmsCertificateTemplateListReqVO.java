package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 证书模板列表 Request VO")
@Data
public class LmsCertificateTemplateListReqVO {

    @Schema(description = "模板名称，模糊匹配", example = "结业")
    private String name;

}
