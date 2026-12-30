package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试中心的答卷详情 Response VO")
@Data
public class ExamPortalAnswerDetailRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;

    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    private String examName;

    @Schema(description = "第几次作答", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer attemptIndex;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "交卷时间")
    private LocalDateTime submitTime;

    @Schema(description = "交卷方式，参见 ExamSubmitTypeEnum 枚举", example = "1")
    private Integer submitType;

    @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal fullScore;

    @Schema(description = "及格分数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private BigDecimal passScore;

    @Schema(description = "成绩", requiredMode = Schema.RequiredMode.REQUIRED, example = "92")
    private BigDecimal totalScore;

    @Schema(description = "是否及格", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean passed;

    @Schema(description = "成绩是否经过复核调整", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean adjusted;

    @Schema(description = "答案与解析是否可见", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean answerVisible;

    @Schema(description = "成绩排名是否可见", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean rankVisible;

    @Schema(description = "本场考试的名次，按最终成绩计算；排名不可见或未上榜时为空", example = "1")
    private Integer rank;

    @Schema(description = "本场考试参与排名的总人数；排名不可见时为空", example = "25")
    private Integer rankTotal;

    @Schema(description = "大题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Section> sections;

    @Schema(description = "试题列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Question> questions;

    @Schema(description = "大题")
    @Data
    public static class Section {

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String key;

        @Schema(description = "大题标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "一、单选题")
        private String title;

        @Schema(description = "得分；答案不可见时为空", example = "28")
        private BigDecimal score;

        @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
        private BigDecimal fullScore;

    }

    @Schema(description = "试题")
    @Data
    public static class Question {

        @Schema(description = "答卷试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String sectionKey;

        @Schema(description = "卷内序号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer sort;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        private BigDecimal fullScore;

        @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
        private String stem;

        @Schema(description = "多媒体配置")
        private ExamQuestionDO.MediaConfig mediaConfig;

        @Schema(description = "选项列表，按考生看到的顺序")
        private List<ExamQuestionDO.Option> options;

        @Schema(description = "作答")
        private List<String> userAnswer;

        @Schema(description = "得分；答案不可见时为空", example = "2")
        private BigDecimal finalScore;

        @Schema(description = "判分结果，参见 ExamAnswerResultEnum 枚举；答案不可见时为空", example = "1")
        private Integer result;

        @Schema(description = "判分说明；答案不可见时为空", example = "漏选得部分分（命中 2/3）")
        private String scoreRemark;

        @Schema(description = "标准答案；答案不可见时为空")
        private ExamQuestionDO.StandardAnswer standardAnswer;

        @Schema(description = "答案解析；答案不可见时为空", example = "火警电话为 119")
        private String analysis;

        @Schema(description = "阅卷评语；答案不可见时为空", example = "要点完整")
        private String markRemark;

    }

}
