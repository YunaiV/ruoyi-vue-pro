package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 进入考场 Response VO")
@Data
public class ExamPortalAnswerEnterRespVO extends ExamPortalAnswerStateRespVO {

    @Schema(description = "会话令牌", example = "b2f1")
    private String sessionToken;

    @Schema(description = "考试编号", example = "1024")
    private Long examinationId;

    @Schema(description = "考试名称", example = "安全生产考核")
    private String examName;

    @Schema(description = "考生姓名", example = "芋道")
    private String nickname;

    @Schema(description = "考生部门", example = "生产制造部")
    private String deptName;

    @Schema(description = "满分", example = "100")
    private BigDecimal fullScore;

    @Schema(description = "最早交卷时间")
    private LocalDateTime minSubmitTime;

    @Schema(description = "是否开启考场防拍屏水印", example = "true")
    private Boolean watermarkEnabled;

    @Schema(description = "是否禁止复制、右键与快捷键", example = "true")
    private Boolean forbidCopy;

    @Schema(description = "大题列表")
    private List<Section> sections;

    @Schema(description = "试题列表")
    private List<Question> questions;

    @Schema(description = "大题")
    @Data
    public static class Section {

        @Schema(description = "大题标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "s1")
        private String key;

        @Schema(description = "大题标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "一、单选题")
        private String title;

    }

    /**
     * 只包含答题需要的字段，不能增加标准答案、解析与判分规则
     */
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

        @Schema(description = "判分说明", example = "漏选得一半分")
        private String ruleText;

        @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
        private String stem;

        @Schema(description = "多媒体配置")
        private ExamQuestionDO.MediaConfig mediaConfig;

        @Schema(description = "听力音频已播放次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private Integer audioPlayCount;

        @Schema(description = "选项列表，已按乱序排列；作答时提交选项标识")
        private List<ExamQuestionDO.Option> options;

        @Schema(description = "填空题的空位数量", example = "2")
        private Integer blankCount;

        @Schema(description = "是否允许上传附件", example = "false")
        private Boolean allowAttachment;

        @Schema(description = "已保存的作答")
        private List<String> userAnswer;

        @Schema(description = "是否标记疑难", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean flagged;

    }

}
