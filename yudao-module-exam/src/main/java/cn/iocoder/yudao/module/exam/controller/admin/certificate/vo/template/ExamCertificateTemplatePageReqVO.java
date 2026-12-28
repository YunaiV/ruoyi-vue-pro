package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 证书模板分页 Request VO")
@Data
public class ExamCertificateTemplatePageReqVO extends PageParam {

    @Schema(description = "模板名称", example = "安全结业证")
    private String name;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
