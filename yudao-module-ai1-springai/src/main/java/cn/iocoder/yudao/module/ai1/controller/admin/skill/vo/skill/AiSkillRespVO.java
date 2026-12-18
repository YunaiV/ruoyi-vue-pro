package cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 技能 Response VO")
@Data
public class AiSkillRespVO {

    @Schema(description = "技能编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "技能名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "order-analysis")
    private String name;

    @Schema(description = "技能简介", requiredMode = Schema.RequiredMode.REQUIRED, example = "订单统计口径与报表格式")
    private String description;

    @Schema(description = "版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.0.0")
    private String version;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "所有者编号", example = "1")
    private Long userId;

    @Schema(description = "是否公开到市场", example = "false")
    private Boolean publicStatus;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

    // ========== 关联字段 ==========

    @Schema(description = "文件数量", example = "3")
    private Integer fileCount;

    @Schema(description = "引用的 Agent 名称列表", example = "[\"订单助手\"]")
    private List<String> agentNames;

}
