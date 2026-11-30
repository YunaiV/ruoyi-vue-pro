package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "匿名访问 - AJ Excel 报表详情、预览 Response VO：只含工作簿和渲染所需字段，不含编号、版本号、审计字段")
@Data
public class AjShareExcelRespVO {

    @Schema(description = "报表名称，取自报表目录", example = "销售报表")
    private String reportName;

    @Schema(description = "报表编码", example = "excel_demo")
    private String reportCode;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON；预览时是本次实际使用的参数")
    private String setParam;

    @Schema(description = "报表内容：Univer 工作簿快照的 JSON 串；预览时是展开数据集之后可直接渲染的快照，公式格只带重算后的值")
    private String content;

    @Schema(description = "报表类型，取自报表目录，参见 AjReportTypeEnum 枚举", example = "excel")
    private String reportType;

    @Schema(description = "数据总计，固定为 0：同 AJ-Report，预览不设置该值", example = "0")
    private long total;

}
