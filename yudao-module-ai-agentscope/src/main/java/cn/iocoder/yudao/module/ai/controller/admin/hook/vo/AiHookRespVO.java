package cn.iocoder.yudao.module.ai.controller.admin.hook.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI Hook Response VO")
@Data
public class AiHookRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "Hook 名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单金额脱敏")
    private String name;

    @Schema(description = "Hook 类型，参见 AiScriptTypeEnum 枚举，只有 1 内置、2 Groovy", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer type;

    @Schema(description = "说明", example = "工具返回的订单金额统一脱敏为金额区间")
    private String description;

    @Schema(description = "内置 Hook 的类全名", example = "cn.iocoder.yudao.module.ai.hook.builtin.AiLogAgentHook")
    private String className;

    @Schema(description = "自定义 Hook 的 Groovy 脚本",
            example = "import cn.iocoder.yudao.module.ai.hook.AiAgentHook;\n"
                    + "import cn.iocoder.yudao.module.ai.hook.AiHookContext;\n"
                    + "public class DemoHook implements AiAgentHook {\n"
                    + "    @Override\n"
                    + "    public void beforeModel(AiHookContext context) {\n"
                    + "        context.setSystemPrompt(context.getSystemPrompt() + \"|请用中文回答\");\n"
                    + "    }\n"
                    + "}\n")
    private String scriptCode;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "选用它的 Agent 数量", example = "2")
    private Long agentCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
