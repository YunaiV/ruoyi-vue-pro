package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - AJ Word 报表 Response VO：不含模板原文、查询参数、数据集编码、编号、版本号、审计字段")
@Data
public class AjShareWordRespVO {

    @Schema(description = "报表名称", example = "销售报告")
    private String reportName;

    @Schema(description = "报表类型，固定为 word", example = "word")
    private String reportType;

    @Schema(description = "填好数据的 Univer 文档快照（IDocumentData）的 JSON 串，仅预览返回")
    private String content;

}
