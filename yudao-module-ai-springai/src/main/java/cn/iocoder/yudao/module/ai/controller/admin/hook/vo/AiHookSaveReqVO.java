package cn.iocoder.yudao.module.ai.controller.admin.hook.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 自定义 Hook 新增/修改 Request VO")
@Data
public class AiHookSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "Hook 名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单金额脱敏")
    @NotBlank(message = "Hook 名称不能为空")
    @Size(max = 100, message = "Hook 名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "说明", example = "工具返回的订单金额统一脱敏为金额区间")
    @Size(max = 512, message = "说明长度不能超过 512 个字符")
    private String description;

    @Schema(description = "Groovy 脚本：一个实现 AiAgentHook 的类", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "import cn.iocoder.yudao.module.ai.hook.AiAgentHook;\n"
                    + "import cn.iocoder.yudao.module.ai.hook.AiHookContext;\n"
                    + "public class DemoHook implements AiAgentHook {\n"
                    + "    @Override\n"
                    + "    public void beforeModel(AiHookContext context) {\n"
                    + "        context.setSystemPrompt(context.getSystemPrompt() + \"|请用中文回答\");\n"
                    + "    }\n"
                    + "}\n")
    @NotBlank(message = "脚本代码不能为空")
    @Size(max = 20000, message = "脚本代码长度不能超过 20000 个字符")
    private String scriptCode;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
