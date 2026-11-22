package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 数据集数据转换项，保存请求、详情响应共用，对应 AJ-Report 的 DataSetTransformDto（字段名映射见数据集导入导出）
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集数据转换 VO")
@Data
public class AjDataSetTransformVO {

    @Schema(description = "转换类型，参见 AjDataSetTransformTypeEnum：js、javaBean（Groovy）、dict（字典翻译）", requiredMode = Schema.RequiredMode.REQUIRED, example = "dict")
    @NotBlank(message = "转换类型不能为空")
    @InEnum(value = AjDataSetTransformTypeEnum.class, message = "转换类型必须是 {value}")
    private String type;

    @Schema(description = "转换脚本：js、javaBean 类型为脚本，非空时需要脚本权限；dict 类型为 {字段: {键: 显示值}} 的 JSON")
    @Size(max = 10800, message = "转换脚本长度不能超过 10800")
    private String transformScript;

    @Schema(description = "排序；保存时按提交顺序从 1 重新编号", example = "1")
    private Integer sort;

}
