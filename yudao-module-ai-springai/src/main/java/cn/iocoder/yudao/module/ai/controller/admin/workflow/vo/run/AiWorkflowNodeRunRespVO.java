package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - AI 工作流节点运行 Response VO")
@Data
public class AiWorkflowNodeRunRespVO {

    @Schema(description = "节点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "llm_1")
    private String nodeKey;

    @Schema(description = "循环轮次，从 0 开始；循环外为 -1", requiredMode = Schema.RequiredMode.REQUIRED, example = "-1")
    private Integer iterationIndex;

    @Schema(description = "节点名称，取自本次运行的图", example = "生成回答")
    private String nodeName;

    @Schema(description = "节点类型，参见 AiWorkflowNodeTypeEnum 枚举；取自本次运行的图", requiredMode = Schema.RequiredMode.REQUIRED, example = "llm")
    private String nodeType;

    @Schema(description = "状态，参见 AiWorkflowNodeRunStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer status;

    @Schema(description = "解析引用后的输入，完整保存")
    private Map<String, Object> inputs;

    @Schema(description = "输出，完整保存")
    private Map<String, Object> outputs;

    @Schema(description = "失败 / 取消原因", example = "执行超时（60 秒）")
    private String errorMessage;

    @Schema(description = "已重试次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer retryCount;

    @Schema(description = "开始时间")
    private LocalDateTime startTime;

    @Schema(description = "结束时间")
    private LocalDateTime endTime;

    @Schema(description = "耗时，单位：毫秒", example = "2810")
    private Long duration;

}
