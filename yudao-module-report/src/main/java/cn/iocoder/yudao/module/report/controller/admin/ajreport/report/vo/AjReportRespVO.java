package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

// TODO @AI：字段之间 ，最好有分隔；
@Schema(description = "管理后台 - AJ 报表 Response VO")
@Data
public class AjReportRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;
    @Schema(description = "报表名称", example = "销售大屏")
    private String name;
    @Schema(description = "报表编码", example = "sales_screen")
    private String code;
    @Schema(description = "分组")
    private String groupName;
    // TODO @AI：“，参见 AjReportTypeEnum：report_screen 大屏报表，report_excel Excel 报表”类似这种，改成 inenum 是不是更好噢？
    // TODO @AI：我想把 type 改成 int 成本高么？不高就改下吧！
    @Schema(description = "报表类型，参见 AjReportTypeEnum：report_screen 大屏报表，report_excel Excel 报表", example = "report_screen")
    private String type;
    @Schema(description = "缩略图，宿主文件服务返回的完整地址")
    private String picUrl;
    @Schema(description = "报表描述")
    private String description;
    @Schema(description = "报表作者")
    private String author;
    @Schema(description = "下载次数", example = "0")
    private Long downloadCount;
    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;
    @Schema(description = "版本号，修改时带回", example = "0")
    private Integer version;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
