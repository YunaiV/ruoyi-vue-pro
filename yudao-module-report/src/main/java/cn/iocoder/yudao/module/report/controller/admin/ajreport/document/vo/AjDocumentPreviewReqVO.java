package cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 数据报表预览、导出、打印 Request VO")
@Data
public class AjDocumentPreviewReqVO {

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "excel_demo")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}", example = "{\"set_a\":{\"year\":\"2024\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192") // 预览、导出时访问者可以改参数值，比保存时的 1024 宽
    private String setParam;

    @Schema(description = "导出的文件格式，参见 AjExcelExportTypeEnum 枚举；仅导出使用：Excel 报表必填，可以是 excel、pdf、word；Word、PDF 报表只导出本格式，可不传",
            example = "excel")
    @InEnum(value = AjExcelExportTypeEnum.class, message = "导出类型必须是 {value}")
    private String exportType;

}
