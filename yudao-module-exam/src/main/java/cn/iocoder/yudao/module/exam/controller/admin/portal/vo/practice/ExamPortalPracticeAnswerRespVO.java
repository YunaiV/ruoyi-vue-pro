package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试中心的刷题判分 Response VO")
@Data
public class ExamPortalPracticeAnswerRespVO {

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long questionId;

    @Schema(description = "判分结果，参见 ExamAnswerResultEnum 枚举；0 表示需要自评", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer result;

    @Schema(description = "作答；重复提交时，返回首次的作答", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> userAnswer;

    @Schema(description = "标准答案", requiredMode = Schema.RequiredMode.REQUIRED)
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "答案解析", example = "火警电话为 119")
    private String analysis;

    @Schema(description = "是否在错题本中", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean wrong;

    @Schema(description = "错题重练的连对次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer rightStreak;

    @Schema(description = "错题重练连对多少次后，移出错题", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer wrongRemoveStreak;

}
