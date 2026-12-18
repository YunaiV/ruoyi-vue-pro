package cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI MCP Response VO")
@Data
public class AiMcpRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "天气查询")
    private String name;

    @Schema(description = "传输方式，参见 AiMcpTransportEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "http")
    private String transport;

    @Schema(description = "服务地址", example = "http://127.0.0.1:8081/mcp")
    private String url;

    @Schema(description = "请求头", example = "{\"Authorization\":\"Bearer xxx\"}")
    private Map<String, String> headers;

    @Schema(description = "完整 MCP 配置，JSON 对象", example = "{\"transport\":\"http\",\"url\":\"http://127.0.0.1:8081/mcp\"}")
    private String config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "描述", example = "查询城市天气")
    private String description;

    @Schema(description = "单次请求超时时间，单位：毫秒", example = "60000")
    private Long requestTimeoutMs;

    @Schema(description = "允许的工具名列表；为空表示没有勾选任何工具")
    private List<String> allowedTools;

    @Schema(description = "调用前需要用户确认的工具名列表")
    private List<String> confirmTools;

    @Schema(description = "工具快照：最近一次连通测试列出的工具")
    private List<AiMcpDO.Tool> toolSchemas;

    @Schema(description = "创建用户编号", example = "1")
    private Long userId;

    @Schema(description = "是否公开到市场", example = "false")
    private Boolean publicStatus;

    @Schema(description = "引用的 Agent 名称列表")
    private List<String> agentNames;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
