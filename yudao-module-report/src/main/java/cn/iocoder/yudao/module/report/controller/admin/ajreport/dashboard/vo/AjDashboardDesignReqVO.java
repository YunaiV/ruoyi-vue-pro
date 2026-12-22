package cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 大屏保存设计 Request VO")
@Data
public class AjDashboardDesignReqVO {

    @Schema(description = "报表编号，取自设计详情：报表删除后同编码重建时，旧设计器的保存被拒绝", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1024")
    @NotNull(message = "报表编号不能为空")
    private Long reportId;

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "sales_screen")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "设计内容：设计器生成的 {dashboard, widgets} JSON 串，原样保存，读设计时原样放在 AjDashboardDesignRespVO 的 content 里",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"dashboard\":{},\"widgets\":[]}")
    @NotBlank(message = "设计内容不能为空")
    private String content;

    @Schema(description = "版本号，必填：带回设计详情或上次保存返回的版本号（还没保存过设计的报表也返回版本号）", example = "0")
    private Integer version;

}
