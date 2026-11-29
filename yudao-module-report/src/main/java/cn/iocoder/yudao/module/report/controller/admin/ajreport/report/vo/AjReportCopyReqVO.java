package cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 报表复制 Request VO")
@Data
public class AjReportCopyReqVO {

    @Schema(description = "被复制的报表编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "报表编号不能为空")
    private Long id;

    @Schema(description = "新报表名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "销售大屏副本")
    @NotBlank(message = "报表名称不能为空")
    @Size(max = 100, message = "报表名称长度不能超过 100")
    private String name;

    @Schema(description = "新报表编码，全局唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "sales_screen_copy")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String code;

}
