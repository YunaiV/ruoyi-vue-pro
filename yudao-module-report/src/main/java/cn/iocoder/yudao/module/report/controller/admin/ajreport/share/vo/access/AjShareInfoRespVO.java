package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "匿名访问 - AJ 分享基本信息 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjShareInfoRespVO {

    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举", example = "screen")
    private String reportType;

    @Schema(description = "报表名称", example = "销售大屏")
    private String reportName;

    @Schema(description = "是否需要输入分享码", example = "true")
    private boolean passwordRequired;

}
