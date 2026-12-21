package cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.version;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "管理后台 - AI 工作流版本 Response VO")
@Data
public class AiWorkflowVersionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工作流编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long workflowId;

    @Schema(description = "版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer version;

    @Schema(description = "图 JSON：发布时的快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "{}")
    private String graph;

    @Schema(description = "发布说明", example = "新增退款金额校验")
    private String remark;

    @Schema(description = "发布人编号", example = "1")
    private String creator;

    @Schema(description = "发布人昵称", example = "芋道")
    private String creatorNickname;

    @Schema(description = "发布时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "模型名称", example = "{\"12\": \"DeepSeek V3\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> models;

    @Schema(description = "Agent 名称", example = "{\"34\": \"客服\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> agents;

    @Schema(description = "知识库名称", example = "{\"56\": \"产品手册\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> knowledges;

    @Schema(description = "MCP 名称", example = "{\"78\": \"高德地图\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> mcps;

    @Schema(description = "工具名称", example = "{\"90\": \"查询订单\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> tools;

    @Schema(description = "消息渠道名称", example = "{\"21\": \"运营群\"}")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Map<Long, String> channels;

}
