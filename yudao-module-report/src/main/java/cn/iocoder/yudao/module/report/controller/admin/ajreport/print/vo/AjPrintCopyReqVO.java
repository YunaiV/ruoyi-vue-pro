package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 打印模板复制 Request VO")
@Data
public class AjPrintCopyReqVO {

    @Schema(description = "源模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "源模板编号不能为空")
    private Long id;

    @Schema(description = "新模板编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "delivery_note_copy")
    @NotBlank(message = "模板编码不能为空")
    @Size(max = 50, message = "模板编码长度不能超过 50")
    @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "模板编码只能包含字母、数字、下划线、点、短横线")
    private String code;

    @Schema(description = "新模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "发货单（副本）")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 100, message = "模板名称长度不能超过 100")
    private String name;

}
