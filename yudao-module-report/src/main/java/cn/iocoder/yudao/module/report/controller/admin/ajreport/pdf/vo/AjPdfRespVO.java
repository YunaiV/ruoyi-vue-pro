package cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ PDF 报表 Response VO")
@Data
public class AjPdfRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "报表编号，取自报表目录；还没保存过内容时也返回，保存时带回", example = "1024")
    private Long reportId;

    @Schema(description = "报表名称，取自报表目录", example = "发票套打")
    private String reportName;

    @Schema(description = "报表编码", example = "pdf_demo")
    private String reportCode;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON")
    private String setParam;

    @Schema(description = "PDF 内容：Univer PDF 快照（IPdfUnitData）的 JSON 串；详情原样返回保存的内容，预览返回填好数据的快照")
    private String content;

    @Schema(description = "仅预览：同次填好数据生成的 PDF 文件，base64（不带 data: 前缀）")
    private String pdfData;

    @Schema(description = "报表类型，取自报表目录，参见 AjReportTypeEnum 枚举", example = "pdf")
    private String reportType;

    @Schema(description = "版本号，设计器保存时带回", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
