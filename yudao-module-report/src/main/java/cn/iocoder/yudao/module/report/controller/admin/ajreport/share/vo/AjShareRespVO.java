package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AJ 报表分享 Response VO；不含分享码（口令）和令牌种子，只有 passwordEnabled")
@Data
public class AjShareRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "分享编码", example = "aB3dE5gH")
    private String code;

    @Schema(description = "有效天数，0 表示永久；参见 report_aj_share_valid_days 数据字典", example = "0")
    private Integer validDays;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

    @Schema(description = "分享链接：应用内路径，前端按当前站点和部署路径补全为完整地址", example = "/report/aj/share-link/aB3dE5gH")
    private String url;

    @Schema(description = "是否设置了分享码（4 位口令）：分享码本身只在创建时返回一次，列表只告诉前端访问时要不要输入", example = "true")
    private boolean passwordEnabled;

    @Schema(description = "报表编码", example = "sales_screen")
    private String reportCode;

    @Schema(description = "报表名称", example = "销售大屏")
    private String reportName;

    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举：创建分享时记录的类型", example = "print")
    private String reportType;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间（创建或最近一次延期）")
    private LocalDateTime updateTime;

}
