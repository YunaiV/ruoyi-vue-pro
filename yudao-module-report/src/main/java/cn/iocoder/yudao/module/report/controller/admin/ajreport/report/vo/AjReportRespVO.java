package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

// TODO @AI：字段之间 ，最好有分隔；DONE：字段之间加空行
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

    // TODO @AI：“，参见 AjReportTypeEnum：report_screen 大屏报表，report_excel Excel 报表”类似这种，改成 inenum 是不是更好噢？DONE：描述改成「参见 AjReportTypeEnum 枚举」；请求 VO 的 type 用 @InEnum 校验，Service 不再手写类型校验
    // TODO @AI：我想把 type 改成 int 成本高么？不高就改下吧！CANCEL：成本高。report_screen、report_excel 是表里存量数据的值，也是匿名分享接口返回的 reportType、
    // 宿主字典 report_aj_report_type 的取值和前端列表、分享页的分支依据，改 int 要迁移数据并改前后端协议，见 AjReportTypeEnum 类注释
    @Schema(description = "报表类型，参见 AjReportTypeEnum 枚举", example = "report_screen")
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
