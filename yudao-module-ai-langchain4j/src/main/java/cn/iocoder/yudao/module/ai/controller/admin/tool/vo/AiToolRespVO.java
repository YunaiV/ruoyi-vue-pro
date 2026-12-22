package cn.iocoder.yudao.module.ai.controller.admin.tool.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 工具 Response VO")
@Data
public class AiToolRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工具标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "order_query")
    private String code;

    @Schema(description = "工具名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单查询")
    private String name;

    @Schema(description = "工具描述", example = "按订单号查询订单状态")
    private String description;

    @Schema(description = "工具分类", example = "查询")
    private String category;

    @Schema(description = "工具类型，参见 AiScriptTypeEnum 枚举", example = "3")
    private Integer type;

    @Schema(description = "入参 JSON Schema", example = "{\"type\":\"object\",\"properties\":{\"orderNo\":{\"type\":\"string\"}}}")
    private String inputSchema;

    @Schema(description = "出参 JSON Schema", example = "{\"type\":\"object\"}")
    private String outputSchema;

    @Schema(description = "Spring Bean 名称", example = "weatherQueryToolCallback")
    private String beanName;

    @Schema(description = "脚本代码；只有所有者能回显", example = "function main(input) { return { result: input.a + input.b } }")
    private String scriptCode;

    @Schema(description = "调用前是否需要用户确认", example = "false")
    private Boolean needConfirm;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

    @Schema(description = "创建用户编号", example = "1")
    private Long userId;

    @Schema(description = "是否公开到广场", example = "false")
    private Boolean publicStatus;

    @Schema(description = "版本号", example = "1.0.0")
    private String version;

    @Schema(description = "引用的 Agent 名称列表")
    private List<String> agentNames;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
