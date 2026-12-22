package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 数据集参数校验 Request VO；字段同查询参数，整行提交，作为校验脚本的入参")
@Data
public class AjDataSetParamVerifyReqVO {

    @Schema(description = "数据集编码", example = "order_list")
    @Size(max = 50, message = "数据集编码长度不能超过 50")
    private String setCode;

    @Schema(description = "参数名", example = "orderNo")
    @Size(max = 50, message = "参数名长度不能超过 50")
    private String name;

    @Schema(description = "参数描述", example = "订单号")
    @Size(max = 100, message = "参数描述长度不能超过 100")
    private String description;

    @Schema(description = "参数类型", example = "string")
    @Size(max = 255, message = "参数类型长度不能超过 255")
    private String type;

    @Schema(description = "示例值", example = "10001")
    @Size(max = 1080, message = "示例值长度不能超过 1080")
    private String sampleValue;

    @Schema(description = "是否必填", example = "true")
    private Boolean required;

    @Schema(description = "校验脚本（JS）", requiredMode = Schema.RequiredMode.REQUIRED, example = "function verification(data){\n\treturn true;\n}")
    @NotBlank(message = "校验脚本不能为空")
    @Size(max = 2048, message = "校验脚本长度不能超过 2048")
    private String validationScript;

    @Schema(description = "排序", example = "1")
    private Integer sort;

}
