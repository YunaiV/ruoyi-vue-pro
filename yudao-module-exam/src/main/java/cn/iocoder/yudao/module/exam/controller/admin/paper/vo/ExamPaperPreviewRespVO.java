package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考试试卷预览 Response VO")
@Data
public class ExamPaperPreviewRespVO {

    @Schema(description = "试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "试卷名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全考核卷")
    private String name;

    @Schema(description = "状态，参见 ExamPaperStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "试卷说明", example = "请认真作答")
    private String remark;

    @Schema(description = "抽题种子，相同种子的试题相同", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long seed;

    @Schema(description = "总分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal totalScore;

    @Schema(description = "建议作答时长，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer suggestMinutes;

    @Schema(description = "大题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Section> sections;

    @Schema(description = "大题")
    @Data
    public static class Section {

        @Schema(description = "大题标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "一、单选题")
        private String title;

        @Schema(description = "试题列表", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Question> questions;

    }

    @Schema(description = "试题")
    @Data
    public static class Question {

        @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long questionId;

        @Schema(description = "卷内序号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer sort;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        private BigDecimal score;

        @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
        private String stem;

        @Schema(description = "选项列表")
        private List<ExamQuestionDO.Option> options;

        @Schema(description = "是否允许上传附件", example = "false")
        private Boolean allowAttachment;

        @Schema(description = "标准答案；不需要答案时为空")
        private ExamQuestionDO.StandardAnswer standardAnswer;

        @Schema(description = "判分规则；不需要答案时为空")
        private ExamQuestionDO.ScoreRule scoreRule;

        @Schema(description = "答案解析；不需要答案时为空", example = "火警电话为 119")
        private String analysis;

    }

}
