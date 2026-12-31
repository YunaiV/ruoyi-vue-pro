package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 工作流运行 Response VO")
@Data
public class AiWorkflowRunRespVO {

    @Schema(description = "运行编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "10086")
    private Long id;

    @Schema(description = "工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long workflowId;

    @Schema(description = "工作流名称；工作流已删除时为空", example = "售后问答")
    private String workflowName;

    @Schema(description = "版本号：正式运行使用的工作流版本；为空表示草稿调试", example = "3")
    private Integer version;

    @Schema(description = "状态，参见 AiWorkflowRunStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer status;

    @Schema(description = "触发用户编号", example = "1")
    private Long userId;

    @Schema(description = "调用参数；分页不返回")
    private Map<String, Object> inputs;

    @Schema(description = "结束节点输出，仅成功时有值；分页不返回")
    private Map<String, Object> outputs;

    @Schema(description = "失败原因", example = "执行超时（60 秒）")
    private String errorMessage;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间")
    private LocalDateTime endTime;

    @Schema(description = "耗时，单位：毫秒", example = "2810")
    private Long duration;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "节点摘要，按开始时间升序；仅 /get 返回")
    private List<Node> nodes;

    @Schema(description = "节点运行摘要")
    @Data
    public static class Node {

        @Schema(description = "节点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "llm_1")
        private String nodeKey;

        @Schema(description = "循环轮次，从 0 开始；循环外为 -1", requiredMode = Schema.RequiredMode.REQUIRED, example = "-1")
        private Integer iterationIndex;

        @Schema(description = "状态，参见 AiWorkflowNodeRunStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Integer status;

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

}
