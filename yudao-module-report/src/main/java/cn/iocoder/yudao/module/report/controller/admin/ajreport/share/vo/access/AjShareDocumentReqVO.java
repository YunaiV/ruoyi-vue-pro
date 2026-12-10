package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.excel.AjExcelExportTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - AJ 数据报表预览、导出、打印 Request VO：只接受查询参数和导出类型，报表、数据范围以库里保存的为准")
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AjShareDocumentReqVO {

    @Schema(description = "查询参数 JSON 字符串，可为空", example = "{\"sales\":{\"region\":\"华东\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192")
    private String setParam;

    @Schema(description = "导出的文件格式，参见 AjExcelExportTypeEnum 枚举；仅导出使用：Excel 报表必填，可以是 excel、pdf、word；Word、PDF 报表只导出本格式，可不传",
            example = "excel")
    @InEnum(value = AjExcelExportTypeEnum.class, message = "导出类型必须是 {value}")
    private String exportType;

}
