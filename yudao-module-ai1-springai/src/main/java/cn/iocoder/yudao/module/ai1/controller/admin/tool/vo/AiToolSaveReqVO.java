package cn.iocoder.yudao.module.ai1.controller.admin.tool.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.script.AiScriptTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 工具新增/修改 Request VO")
@Data
public class AiToolSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "工具标识，对模型暴露的函数名", requiredMode = Schema.RequiredMode.REQUIRED, example = "order_query")
    @NotEmpty(message = "工具标识不能为空")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{0,63}$", message = "工具标识只能包含字母、数字、下划线，以字母开头，最长 64 位")
    private String code;

    @Schema(description = "工具名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单查询")
    @NotEmpty(message = "工具名称不能为空")
    @Size(max = 100, message = "工具名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "工具描述，发给模型", requiredMode = Schema.RequiredMode.REQUIRED, example = "按订单号查询订单状态")
    @NotEmpty(message = "工具描述不能为空")
    @Size(max = 1024, message = "工具描述长度不能超过 1024 个字符")
    private String description;

    @Schema(description = "工具分类", example = "查询")
    @Size(max = 64, message = "工具分类长度不能超过 64 个字符")
    private String category;

    @Schema(description = "工具类型，参见 AiScriptTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    @NotNull(message = "工具类型不能为空")
    @InEnum(AiScriptTypeEnum.class)
    private Integer type;

    @Schema(description = "入参 JSON Schema", example = "{\"type\":\"object\",\"properties\":{\"orderNo\":{\"type\":\"string\"}}}")
    @Size(max = 20000, message = "入参 JSON Schema 长度不能超过 20000 个字符")
    private String inputSchema;

    @Schema(description = "出参 JSON Schema", example = "{\"type\":\"object\"}")
    @Size(max = 20000, message = "出参 JSON Schema 长度不能超过 20000 个字符")
    private String outputSchema;

    @Schema(description = "Spring Bean 名称，内置工具必填", example = "weatherQueryToolCallback")
    @Size(max = 255, message = "Bean 名称长度不能超过 255 个字符")
    private String beanName;

    @Schema(description = "脚本代码，Groovy、JavaScript 工具必填", example = "function main(input) { return { result: input.a + input.b } }")
    @Size(max = 100000, message = "脚本代码长度不能超过 100000 个字符")
    private String scriptCode;

    @Schema(description = "调用前是否需要用户确认", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否需要确认不能为空")
    private Boolean needConfirm;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "版本号", example = "1.0.0")
    @Pattern(regexp = "^\\d+\\.\\d+\\.\\d+$", message = "版本号格式为 主版本.次版本.修订号，例如 1.0.0")
    private String version;

    @AssertTrue(message = "内置工具的 Bean 名称不能为空")
    @JsonIgnore
    public boolean isBeanNameValid() {
        return !AiScriptTypeEnum.isBean(type) || StrUtil.isNotBlank(beanName);
    }

    @AssertTrue(message = "自定义工具的脚本代码不能为空")
    @JsonIgnore
    public boolean isScriptValid() {
        return !(AiScriptTypeEnum.isGroovy(type) || AiScriptTypeEnum.isJavaScript(type)) || StrUtil.isNotBlank(scriptCode);
    }

}
