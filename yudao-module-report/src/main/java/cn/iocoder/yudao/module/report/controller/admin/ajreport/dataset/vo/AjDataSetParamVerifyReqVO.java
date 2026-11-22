package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 对应 AJ-Report 的 DataSetParamValidationParam
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集参数校验 Request VO")
@Data
public class AjDataSetParamVerifyReqVO {

    @Schema(description = "示例值", example = "10001")
    @Size(max = 1080, message = "示例值长度不能超过 1080")
    private String sampleValue;

    @Schema(description = "校验脚本（JS）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "校验脚本不能为空")
    @Size(max = 2048, message = "校验脚本长度不能超过 2048")
    private String validationScript;

}
