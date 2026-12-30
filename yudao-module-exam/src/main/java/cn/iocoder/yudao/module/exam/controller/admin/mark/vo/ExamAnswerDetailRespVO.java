package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 答卷详情 Response VO；用于阅卷人、管理员，考生使用独立的 VO")
@Data
public class ExamAnswerDetailRespVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long examinationId;
    @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
    private String examName;

    @Schema(description = "是否匿名阅卷；为是时，考生信息都为空", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;
    @Schema(description = "考生姓名", example = "芋道")
    private String nickname;
    @Schema(description = "考生部门", example = "生产制造部")
    private String deptName;

    @Schema(description = "第几次作答", example = "1")
    private Integer attemptIndex;

    @Schema(description = "开考时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "交卷时间")
    private LocalDateTime submitTime;

    @Schema(description = "交卷方式，参见 ExamSubmitTypeEnum 枚举", example = "1")
    private Integer submitType;

    @Schema(description = "切屏次数；阅卷人不可见", example = "1")
    private Integer switchCount;

    @Schema(description = "答卷状态，参见 ExamAnswerStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer status;

    @Schema(description = "答卷的阅卷状态，参见 ExamAnswerMarkStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer markStatus;

    @Schema(description = "是否可以打分", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean editable;

    @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private BigDecimal fullScore;

    @Schema(description = "及格分数；阅卷人不可见", example = "60")
    private BigDecimal passScore;

    @Schema(description = "客观分；阅卷人不可见", example = "62")
    private BigDecimal objectiveScore;

    @Schema(description = "主观分；阅卷人不可见", example = "27")
    private BigDecimal subjectiveScore;

    @Schema(description = "总分；阅卷人不可见", example = "89")
    private BigDecimal totalScore;

    @Schema(description = "是否及格；阅卷人不可见，未出分时为空", example = "true")
    private Boolean passed;

    @Schema(description = "成绩公布策略，参见 ExamScoreVisibleTypeEnum 枚举；阅卷人不可见", example = "3")
    private Integer scoreVisibleType;

    @Schema(description = "成绩是否已公布，包含整场公布与单份公布；阅卷人不可见", example = "false")
    private Boolean scorePublished;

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

    }

    @Schema(description = "试题")
    @Data
    public static class Question {

        @Schema(description = "答卷试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long questionId;

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String sectionKey;

        @Schema(description = "卷内序号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer sort;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        private Integer type;

        @Schema(description = "满分", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private BigDecimal fullScore;

        @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "简述应急处置步骤")
        private String stem;

        @Schema(description = "多媒体配置")
        private ExamQuestionDO.MediaConfig mediaConfig;

        @Schema(description = "选项列表，按考生看到的顺序")
        private List<ExamQuestionDO.Option> options;

        @Schema(description = "标准答案")
        private ExamQuestionDO.StandardAnswer standardAnswer;

        @Schema(description = "判分规则")
        private ExamQuestionDO.ScoreRule scoreRule;

        @Schema(description = "答案解析", example = "先断电，再灭火")
        private String analysis;

        @Schema(description = "作答")
        private List<String> userAnswer;

        @Schema(description = "判分结果，参见 ExamAnswerResultEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer result;

        @Schema(description = "自动判分的得分", example = "10")
        private BigDecimal autoScore;

        @Schema(description = "最终得分", example = "9")
        private BigDecimal finalScore;

        @Schema(description = "判分说明", example = "漏选得部分分（命中 2/3）")
        private String scoreRemark;

        @Schema(description = "阅卷状态，参见 ExamQuestionMarkStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer markStatus;

        @Schema(description = "评语", example = "要点完整")
        private String markRemark;

        @Schema(description = "打分时间；退回重阅后保留原打分时间，从未打分时为空")
        private LocalDateTime markTime;

    }

}
