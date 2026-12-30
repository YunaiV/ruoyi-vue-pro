package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试中心的刷题试题 Response VO；只有背题模式包含答案与解析")
@Data
public class ExamPortalPracticeQuestionRespVO {

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer difficulty;

    @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
    private String stem;

    @Schema(description = "多媒体配置")
    private ExamQuestionDO.MediaConfig mediaConfig;

    @Schema(description = "选项列表")
    private List<ExamQuestionDO.Option> options;

    @Schema(description = "填空题的空位数量", example = "2")
    private Integer blankCount;

    @Schema(description = "是否已收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean favorite;

    // ========== 以下字段只在背题模式返回 ==========

    @Schema(description = "标准答案")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "判分规则")
    private ExamQuestionDO.ScoreRule scoreRule;

    @Schema(description = "答案解析", example = "火警电话为 119")
    private String analysis;

}
