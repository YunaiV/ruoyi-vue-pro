package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "匿名访问 - AJ 数据报表详情、预览 Response VO：只含可以公开的字段，不含编号、版本号、审计字段；各类型给哪些字段见字段说明")
@Data
public class AjShareDocumentRespVO {

    @Schema(description = "报表名称", example = "销售报表")
    private String reportName;

    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举", example = "excel")
    private String reportType;

    @Schema(description = "报表编码，仅 Excel 报表返回", example = "excel_demo")
    private String reportCode;

    @Schema(description = "数据集编码，仅 Excel 报表返回", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON，仅 Excel 报表返回；预览时是本次实际使用的参数", example = "{\"sales\":{\"region\":\"华东\"}}")
    private String setParam;

    @Schema(description = "Excel 报表：Univer 工作簿快照的 JSON 串，详情是模板，预览是展开数据集之后可直接渲染的快照；"
            + "Word 报表：仅预览返回，填好数据的 Univer 文档快照；PDF 报表：仅预览返回，按渲染白名单组装的公开快照",
            example = "{\"id\":\"w\",\"sheetOrder\":[\"a\"],\"styles\":{},"
                    + "\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                    + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\","
                    + "\"cellData\":{\"0\":{\"0\":{\"v\":\"x\",\"t\":1},"
                    + "\"1\":{\"v\":\"y\",\"t\":1,\"s\":{\"vt\":2}}}}}}}")
    private String content;

}
