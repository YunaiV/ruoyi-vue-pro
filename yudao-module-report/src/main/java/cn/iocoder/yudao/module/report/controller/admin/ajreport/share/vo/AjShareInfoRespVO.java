package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "匿名访问 - AJ 分享基本信息 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjShareInfoRespVO {

    @Schema(description = "报表类型：report_screen 大屏报表，report_excel Excel 报表", example = "report_screen")
    private String reportType;

    @Schema(description = "报表名称", example = "销售大屏")
    private String reportName;

    @Schema(description = "是否需要输入分享码", example = "true")
    private boolean passwordRequired;

}
