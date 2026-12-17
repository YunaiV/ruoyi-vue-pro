package cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 工作流 Response VO")
@Data
public class AiWorkflowRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "工作流标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "FLOW")
    private String code;

    @Schema(description = "工作流名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "工作流")
    private String name;

    @Schema(description = "备注", requiredMode = Schema.RequiredMode.REQUIRED, example = "工作流")
    private String remark;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "工作流模型 JSON：所有者、管理员读到草稿，其他用户读到线上版本；分页不返回", example = "{}")
    private String graph;

    @Schema(description = "线上版本号；为空表示还没有发布", example = "3")
    private Integer version;

    @Schema(description = "所属用户编号", example = "1")
    private Long userId;

    @Schema(description = "所属用户昵称", example = "芋道")
    private String userNickname;

    @Schema(description = "是否公开到工作流广场", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean publicStatus;

    @Schema(description = "节点数量", example = "5")
    private Integer nodeCount;

    @Schema(description = "连线数量", example = "4")
    private Integer edgeCount;

    @Schema(description = "草稿是否有未发布的修改；只在获得单个工作流、并且是所有者或管理员时返回", example = "true")
    private Boolean draftChanged;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "时间戳格式")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "时间戳格式")
    private LocalDateTime updateTime;

}
