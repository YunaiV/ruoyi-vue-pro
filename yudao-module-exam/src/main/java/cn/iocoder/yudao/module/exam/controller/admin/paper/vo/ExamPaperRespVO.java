package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 考试试卷 Response VO")
@Data
public class ExamPaperRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "试卷名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全考核卷")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "1024")
    private Long categoryId;
    @Schema(description = "分类名称", example = "年度考核")
    private String categoryName;

    @Schema(description = "组卷模式，参见 ExamPaperModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer mode;

    @Schema(description = "总分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal totalScore;

    @Schema(description = "自动判分的满分；小于总分时需要人工阅卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "80")
    private BigDecimal objectiveScore;

    @Schema(description = "总题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "35")
    private Integer questionCount;

    @Schema(description = "建议作答时长，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer suggestMinutes;

    @Schema(description = "状态，参见 ExamPaperStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    @Schema(description = "使用该试卷的考试数", example = "3")
    private Long examCount;

    @Schema(description = "乐观锁版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer version;

    @Schema(description = "试卷说明", example = "请认真作答")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
