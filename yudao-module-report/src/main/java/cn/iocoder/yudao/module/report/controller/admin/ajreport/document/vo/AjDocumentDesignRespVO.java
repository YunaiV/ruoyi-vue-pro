package cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ 数据报表设计详情、预览 Response VO：Excel、Word、PDF 共用")
@Data
public class AjDocumentDesignRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "报表编号；还没保存过内容时也返回，保存设计时带回", example = "1024")
    private Long reportId;

    @Schema(description = "报表名称", example = "销售报表")
    private String reportName;

    @Schema(description = "报表编码", example = "excel_demo")
    private String reportCode;

    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举：页面按它判断是不是本设计器、查看器的报表", example = "excel")
    private String reportType;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON；预览时是本次实际使用的参数", example = "{\"set_a\":{\"year\":\"2024\"}}")
    private String setParam;

    @Schema(description = "设计内容：报表类型对应的 Univer 快照的 JSON 串；设计详情原样返回保存的内容，预览返回填好数据的快照",
            example = "{\"id\":\"w\",\"sheetOrder\":[\"a\"],\"styles\":{},"
                    + "\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                    + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\","
                    + "\"cellData\":{\"0\":{\"0\":{\"v\":\"x\",\"t\":1},"
                    + "\"1\":{\"v\":\"y\",\"t\":1,\"s\":{\"vt\":2}}}}}}}")
    private String content;

    @Schema(description = "版本号，保存设计时带回", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
