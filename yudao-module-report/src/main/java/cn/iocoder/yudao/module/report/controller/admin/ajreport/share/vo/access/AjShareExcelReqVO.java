package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - AJ Excel 报表预览、导出 Request VO：只接受查询参数和导出类型，数据范围以库里保存的为准")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjShareExcelReqVO {

    @Schema(description = "查询参数 JSON 字符串，可为空", example = "{\"sales\":{\"region\":\"华东\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192")
    private String setParam;

    @Schema(description = "导出类型，仅导出时使用：gaea_template_excel 导出 xlsx，gaea_template_pdf 导出 PDF，gaea_template_word 导出 Word（docx）",
            example = "gaea_template_excel")
    @Size(max = 50, message = "导出类型长度不能超过 50")
    private String exportType;

}
