package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

// TODO @AI：空行要加下；DONE
@Schema(description = "管理后台 - AJ 报表分享 Response VO；不含分享码（口令）和令牌种子，只有 passwordEnabled")
@Data
public class AjShareRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "分享编码")
    private String code;

    @Schema(description = "有效天数，0 表示永久")
    private Integer validDays;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

    @Schema(description = "分享链接")
    private String url;

    @Schema(description = "是否设置了分享码（4 位口令）：分享码本身只在创建时返回一次，列表只告诉前端访问时要不要输入")
    private boolean passwordEnabled;

    @Schema(description = "报表编码")
    private String reportCode;

    @Schema(description = "报表名称")
    private String reportName;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间（创建或最近一次延期）")
    private LocalDateTime updateTime;

}
