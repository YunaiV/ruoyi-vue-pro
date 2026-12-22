package cn.iocoder.yudao.module.hrm.controller.admin.performance.vo.assessment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - HRM 员工绩效指标 Response VO")
@Data
public class HrmPerformanceAssessmentQuotaRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "员工绩效考核编号", example = "1024")
    private Long assessmentId;

    @Schema(description = "员工绩效维度编号", example = "2048")
    private Long dimensionId;

    @Schema(description = "是否允许编辑", example = "true")
    private Boolean allowEdit;

    @Schema(description = "预设值", example = "true")
    private Boolean preset;

    @Schema(description = "维度名称", example = "工作业绩")
    private String dimensionName;

    @Schema(description = "指标名称", example = "销售目标达成率")
    private String name;

    @Schema(description = "指标说明", example = "按季度销售目标计算")
    private String description;

    @Schema(description = "标准值", example = "完成率达到 100% 得满分")
    private String standard;

    @Schema(description = "维度权重", example = "60")
    private BigDecimal dimensionWeight;

    @Schema(description = "指标权重", example = "50")
    private BigDecimal weight;

    @Schema(description = "分数类型", example = "1")
    private Integer scoreType;

    @Schema(description = "目标值", example = "100%")
    private String targetValue;

    @Schema(description = "实际值", example = "95%")
    private String actualValue;

    @Schema(description = "自评分数", example = "90")
    private BigDecimal selfScore;

    @Schema(description = "评分人得分", example = "88")
    private BigDecimal reviewerScore;

    @Schema(description = "最终得分", example = "89")
    private BigDecimal finalScore;

    @Schema(description = "说明", example = "本阶段评分完成")
    private String comment;

    @Schema(description = "排序", example = "1")
    private Integer sort;

}
