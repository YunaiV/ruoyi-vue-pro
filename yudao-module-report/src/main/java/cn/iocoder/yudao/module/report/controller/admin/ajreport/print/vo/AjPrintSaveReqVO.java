package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 打印模板新增/修改 Request VO")
@Data
public class AjPrintSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "模板编码，同租户唯一，创建后不可修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "delivery_note")
    @NotBlank(message = "模板编码不能为空")
    @Size(max = 50, message = "模板编码长度不能超过 50")
    @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "模板编码只能包含字母、数字、下划线、点、短横线")
    private String code;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "发货单")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 100, message = "模板名称长度不能超过 100")
    private String name;

    @Schema(description = "模板内容 JSON（paper 纸张、template 为 HiPrint 模板），按最低安全规则校验：新增时必填；修改时不使用，版式在保存设计的接口里改",
            example = "{\"paper\":{\"width\":210,\"height\":297},"
                    + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},\"options\":{\"field\":\"order.orderNo\"}}]}]}}")
    private String content;

    @Schema(description = "关联的数据集编码：新增时为空不关联；修改时不使用，关联在保存设计的接口里改", example = "order_list")
    @Size(max = 50, message = "数据集编码长度不能超过 50")
    private String setCode;

    @Schema(description = "备注", example = "你猜")
    @Size(max = 255, message = "备注长度不能超过 255")
    private String remark;

    @Schema(description = "版本号，修改时必填，取自详情", example = "0")
    private Integer version;

}
