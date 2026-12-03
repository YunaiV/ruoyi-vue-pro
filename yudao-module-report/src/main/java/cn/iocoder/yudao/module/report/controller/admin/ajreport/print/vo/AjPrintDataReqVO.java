package cn.iocoder.yudao.module.report.controller.admin.ajreport.print.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 打印模板取数 Request VO")
@Data
public class AjPrintDataReqVO {

    @Schema(description = "模板编号：按库里保存的模板关联的数据集取数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "模板编号不能为空")
    private Long id;

    @Schema(description = "模板版本号：取自打开预览、设计器时的详情（或设计器保存后返回的）；与库里的不一致时拒绝，提示重新打开",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "模板版本号不能为空")
    private Integer version;

    @Schema(description = "数据集查询参数 JSON，形如 {\"数据集编码\":{\"参数名\":\"值\"}}，同 Word、PDF 预览；"
            + "只取模板关联的数据集、且数据集声明过的参数，其余忽略", example = "{\"order_list\":{\"orderNo\":\"SO001\"}}")
    @Size(max = 8192, message = "查询参数长度不能超过 8192")
    private String setParam;

}
