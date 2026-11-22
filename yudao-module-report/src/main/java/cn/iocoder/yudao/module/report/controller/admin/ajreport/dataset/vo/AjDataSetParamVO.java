package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 数据集查询参数项，保存请求、详情响应共用，对应 AJ-Report 的 DataSetParamDto（字段名映射见数据集导入导出）
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集查询参数 VO")
@Data
public class AjDataSetParamVO {

    @Schema(description = "参数名，对应 SQL 里的 ${参数名}", requiredMode = Schema.RequiredMode.REQUIRED, example = "orderNo")
    @NotBlank(message = "参数名不能为空")
    @Size(max = 50, message = "参数名长度不能超过 50")
    private String name;

    @Schema(description = "参数描述", example = "订单号")
    @Size(max = 100, message = "参数描述长度不能超过 100")
    private String description;

    @Schema(description = "参数类型", example = "string")
    @Size(max = 255, message = "参数类型长度不能超过 255")
    private String type;

    @Schema(description = "示例值，预览取数和设计器的默认参数值", example = "10001")
    @Size(max = 1080, message = "示例值长度不能超过 1080")
    private String sampleValue;

    @Schema(description = "是否必填；为空时按必填处理", example = "true")
    private Boolean required;

    @Schema(description = "校验脚本（JS），返回 true 表示通过，也可以返回转换后的参数值；非空时需要脚本权限")
    @Size(max = 2048, message = "校验脚本长度不能超过 2048")
    private String validationScript;

    @Schema(description = "排序；保存时按提交顺序从 1 重新编号", example = "1")
    private Integer sort;

}
