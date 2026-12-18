package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.knowledge;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI 知识库 Response VO")
@Data
public class AiKnowledgeRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "24790")
    private Long id;

    @Schema(description = "知识库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "ruoyi-vue-pro 用户指南")
    private String name;

    @Schema(description = "知识库描述", example = "帮助你快速构建系统")
    private String description;

    @Schema(description = "头像", example = "https://www.iocoder.cn/avatar.png")
    private String avatar;

    @Schema(description = "创建用户编号", example = "1")
    private Long userId;

    @Schema(description = "所有者昵称", example = "芋道")
    private String ownerName;

    @Schema(description = "是否公开到市场（仅控制台使用，用户侧页面不展示）", example = "false")
    private Boolean publicStatus;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "向量模型编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "14")
    private Long embeddingModelId;

    @Schema(description = "向量模型标识（按编号从模型表读取）", example = "text-embedding-v3")
    private String embeddingModel;

    @Schema(description = "向量模型名称（按编号从模型表读取）", example = "通义向量")
    private String embeddingModelName;

    @Schema(description = "重排模型编号", example = "15")
    private Long rerankModelId;

    @Schema(description = "重排模型标识快照", example = "gte-rerank")
    private String rerankModel;

    @Schema(description = "图片文字识别模型编号", example = "16")
    private Long ocrModelId;

    @Schema(description = "检索模式，参见 AiKnowledgeRetrievalModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "VECTOR")
    private String retrievalMode;

    @Schema(description = "全文索引状态，参见 AiKnowledgeSearchIndexStatusEnum 枚举", example = "0")
    private Integer searchIndexStatus;

    @Schema(description = "检索配置（原样返回，保存时已补全缺省值）")
    private AiKnowledgeDO.SearchConfig searchConfig;

    @Schema(description = "解析配置（原样返回，保存时已补全缺省值）")
    private AiKnowledgeDO.ParseConfig parseConfig;

    @Schema(description = "上传去重配置（原样返回，保存时已补全缺省值）")
    private AiKnowledgeDO.DedupConfig dedupConfig;

    @Schema(description = "文档数（仅处理完成）", example = "10")
    private Integer documentCount;

    @Schema(description = "分段数（仅处理完成的文档）", example = "100")
    private Integer chunkCount;

    @Schema(description = "引用的 Agent 名称列表（控制台展示）", example = "[\"订单助手\"]")
    private List<String> agentNames;

    @Schema(description = "引用的 Agent 数", example = "3")
    private Integer agentCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
