package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集复制 Request VO")
@Data
public class AjDataSetCopyReqVO {

    @Schema(description = "被复制的数据集编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "新数据集编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "order_list_copy")
    @NotBlank(message = "数据集编码不能为空")
    @Size(max = 50, message = "数据集编码长度不能超过 50")
    private String code;

    @Schema(description = "新数据集名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单列表（副本）")
    @NotBlank(message = "数据集名称不能为空")
    @Size(max = 100, message = "数据集名称长度不能超过 100")
    private String name;

}
