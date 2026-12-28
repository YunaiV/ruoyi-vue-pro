package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考试试卷组卷保存 Request VO")
@Data
public class ExamPaperComposeSaveReqVO {

    @Schema(description = "试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试卷编号不能为空")
    private Long id;

    @Schema(description = "乐观锁版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "版本号不能为空")
    private Integer version;

    @Schema(description = "大题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "大题列表不能为空")
    @Size(max = 20, message = "大题不能超过 20 个")
    @Valid
    private List<Section> sections;

    @Schema(description = "抽题规则列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "抽题规则列表不能为空")
    @Size(max = 100, message = "抽题规则不能超过 100 条")
    @Valid
    private List<Rule> rules;

    @Schema(description = "固定试题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "固定试题列表不能为空")
    @Size(max = 300, message = "固定试题不能超过 300 道")
    @Valid
    private List<Question> questions;

    @Schema(description = "大题")
    @Data
    public static class Section {

        @Schema(description = "大题标识，试卷内唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        @NotBlank(message = "大题标识不能为空")
        @Size(max = 32, message = "大题标识长度不能超过 32 个字符")
        private String key;

        @Schema(description = "大题标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "一、单选题")
        @NotBlank(message = "大题标题不能为空")
        @Size(max = 100, message = "大题标题长度不能超过 100 个字符")
        private String title;

        @Schema(description = "出题方式，参见 ExamPaperModeEnum 枚举；只支持固定、随机", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "出题方式不能为空")
        @InEnum(ExamPaperModeEnum.class)
        private Integer mode;

    }

    @Schema(description = "抽题规则")
    @Data
    public static class Rule {

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        @NotBlank(message = "大题标识不能为空")
        @Size(max = 32, message = "大题标识长度不能超过 32 个字符")
        private String sectionKey;

        @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "题库编号不能为空")
        private Long bankId;

        @Schema(description = "知识点编号，0 表示不限", example = "0")
        private Long knowledgeId;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "题型不能为空")
        @InEnum(ExamQuestionTypeEnum.class)
        private Integer questionType;

        @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举；0 表示不限", example = "0")
        private Integer difficulty;

        @Schema(description = "抽题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        @NotNull(message = "抽题数不能为空")
        @Min(value = 1, message = "抽题数不能小于 1")
        @Max(value = 300, message = "抽题数不能大于 300")
        private Integer questionCount;

        @Schema(description = "每题分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        @NotNull(message = "分值不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "分值必须大于 0")
        @DecimalMax(value = "1000", message = "分值不能大于 1000")
        @Digits(integer = 4, fraction = 2, message = "分值最多保留 2 位小数")
        private BigDecimal score;

    }

    @Schema(description = "固定试题")
    @Data
    public static class Question {

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        @NotBlank(message = "大题标识不能为空")
        @Size(max = 32, message = "大题标识长度不能超过 32 个字符")
        private String sectionKey;

        @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "试题编号不能为空")
        private Long questionId;

        @Schema(description = "分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        @NotNull(message = "分值不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "分值必须大于 0")
        @DecimalMax(value = "1000", message = "分值不能大于 1000")
        @Digits(integer = 4, fraction = 2, message = "分值最多保留 2 位小数")
        private BigDecimal score;

        @Schema(description = "覆写的判分规则，为空表示使用试题的规则")
        private ExamQuestionDO.ScoreRule scoreRule;

    }

}
