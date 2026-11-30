package cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ Word 报表预览、导出 Request VO")
@Data
public class AjWordPreviewReqVO {

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "word_demo")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}；按参数覆盖库里保存的查询参数",
            example = "{\"set_a\":{\"year\":\"2024\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192") // 同 Excel 预览、导出
    private String setParam;

}
