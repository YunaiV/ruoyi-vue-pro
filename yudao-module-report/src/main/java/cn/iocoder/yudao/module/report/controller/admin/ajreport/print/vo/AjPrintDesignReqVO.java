package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 打印模板保存设计 Request VO")
@Data
public class AjPrintDesignReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "模板内容 JSON（paper 纸张、template 为 HiPrint 模板），保存时按最低安全规则校验",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"paper\":{\"width\":210,\"height\":297},"
                    + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},\"options\":{\"field\":\"order.orderNo\"}}]}]}}")
    @NotBlank(message = "模板内容不能为空")
    private String content;

    @Schema(description = "关联的数据集编码：为空（null）沿用原关联，空串解除关联", example = "order_list")
    @Size(max = 50, message = "数据集编码长度不能超过 50")
    private String setCode;

    @Schema(description = "版本号，必填：取自详情或上次保存设计返回的版本号", example = "0")
    private Integer version;

}
