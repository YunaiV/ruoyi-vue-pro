package cn.iocoder.yudao.module.report.controller.admin.ajreport.excel.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理后台 - AJ Excel 报表 Response VO，基于 AJ-Report 的 ReportExcelDto（jsonStr 改名为 content）
 *
 * 去掉了源的 enableFlag、createBy、updateBy、reportGroup：设计器、查看器不使用；Excel 是否可用以报表的状态为准
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ Excel 报表 Response VO")
@Data
public class AjExcelRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "报表名称，取自报表目录", example = "销售报表")
    private String reportName;

    @Schema(description = "报表编码", example = "excel_demo")
    private String reportCode;

    @Schema(description = "数据集编码", example = "[\"set_a\", \"set_b\"]")
    private List<String> setCodes;


    @Schema(description = "数据集查询参数 JSON；预览时是本次实际使用的参数")
    private String setParam;

    @Schema(description = "报表（工作簿）JSON 串；预览时是展开数据集之后可直接渲染的工作簿")
    private String content;

    @Schema(description = "报表类型，取自报表目录，参见 AjReportTypeEnum 枚举", example = "excel")
    private String reportType;

    @Schema(description = "数据总计：预览时为本次用到的各数据集的数据行数之和，其他接口为 0", example = "100")
    private long total;

    @Schema(description = "版本号，设计器保存时带回", example = "0")
    private Integer version;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
