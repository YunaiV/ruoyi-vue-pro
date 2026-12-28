package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考试试卷组卷信息 Response VO")
@Data
public class ExamPaperComposeRespVO {

    @Schema(description = "试卷信息", requiredMode = Schema.RequiredMode.REQUIRED)
    private ExamPaperRespVO paper;

    @Schema(description = "大题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ExamPaperDO.Section> sections;

    @Schema(description = "抽题规则列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Rule> rules;

    @Schema(description = "固定试题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Question> questions;

    @Schema(description = "抽题规则")
    @Data
    public static class Rule {

        @Schema(description = "规则编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String sectionKey;

        @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long bankId;
        @Schema(description = "题库名称", example = "消防题库")
        private String bankName;

        @Schema(description = "知识点编号，0 表示不限", example = "0")
        private Long knowledgeId;
        @Schema(description = "知识点名称", example = "灭火器材")
        private String knowledgeName;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer questionType;

        @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举；0 表示不限", example = "0")
        private Integer difficulty;

        @Schema(description = "抽题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer questionCount;

        @Schema(description = "每题分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        private BigDecimal score;

    }

    @Schema(description = "固定试题")
    @Data
    public static class Question {

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String sectionKey;

        @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long questionId;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer questionType;

        @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举", example = "2")
        private Integer difficulty;

        @Schema(description = "题干的纯文本摘要", example = "火警电话是？")
        private String stemText;

        @Schema(description = "分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        private BigDecimal score;

        @Schema(description = "覆写的判分规则，为空表示使用试题的规则")
        private ExamQuestionDO.ScoreRule scoreRule;

        @Schema(description = "试题的判分规则")
        private ExamQuestionDO.ScoreRule defaultScoreRule;

        @Schema(description = "试题是否有效；已删除或停用时为 false", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean valid;

    }

}
