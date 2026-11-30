package cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AJ Word 报表 Response VO")
@Data
public class AjWordRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "报表编号，取自报表目录；还没保存过内容时也返回，保存时带回", example = "1024")
    private Long reportId;

    @Schema(description = "报表名称，取自报表目录", example = "销售报告")
    private String reportName;

    @Schema(description = "报表编码", example = "word_demo")
    private String reportCode;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;

    @Schema(description = "数据集查询参数 JSON")
    private String setParam;

    @Schema(description = "文档内容：Univer 文档快照（IDocumentData）的 JSON 串，原样返回保存的内容")
    private String content;

    @Schema(description = "报表类型，取自报表目录，参见 AjReportTypeEnum 枚举", example = "word")
    private String reportType;

    @Schema(description = "版本号，设计器保存时带回", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
