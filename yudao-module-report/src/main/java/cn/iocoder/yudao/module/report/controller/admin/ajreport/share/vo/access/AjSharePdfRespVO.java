package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - AJ PDF 报表 Response VO：不含模板原文、快照、底图原文件、查询参数、数据集编码、编号、版本号、审计字段")
@Data
public class AjSharePdfRespVO {

    @Schema(description = "报表名称", example = "发票套打")
    private String reportName;

    @Schema(description = "报表类型，固定为 pdf", example = "pdf")
    private String reportType;

    @Schema(description = "仅预览：服务端填好数据生成的 PDF 文件，base64（不带 data: 前缀）")
    private String pdfData;

}
