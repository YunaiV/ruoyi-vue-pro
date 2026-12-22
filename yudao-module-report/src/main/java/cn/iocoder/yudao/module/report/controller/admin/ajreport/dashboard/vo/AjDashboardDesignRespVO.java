package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AJ 大屏设计内容 Response VO：读设计、预览、匿名分享共用")
@Data
public class AjDashboardDesignRespVO {

    @Schema(description = "报表编号：报表存在时返回（还没保存过设计时也有），报表不存在时为空；保存设计时带回", example = "1024")
    private Long reportId;

    @Schema(description = "报表编码", example = "sales_screen")
    private String reportCode;

    @Schema(description = "报表版本号：报表存在时返回（还没保存过设计时为 0）；保存设计时带回", example = "0")
    private Integer version;

    @Schema(description = "设计内容：原样返回保存设计请求里的 content（{dashboard, widgets} JSON 串）；还没保存过设计时为空", example = "{\"dashboard\":{},\"widgets\":[]}")
    private String content;

}
