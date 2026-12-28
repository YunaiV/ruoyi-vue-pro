package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 答卷列表的题目列 Response VO")
@Data
public class SurveyAnswerColumnRespVO {

    @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
    private String key;

    @Schema(description = "矩阵行 Key；非矩阵题为空", example = "q_1_r1")
    private String rowKey;

    @Schema(description = "标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您的性别")
    private String title;

    @Schema(description = "题型，参见 SurveyQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "radio")
    private String type;

    @Schema(description = "是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean removed;

    @Schema(description = "最后一次出现的版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer version;

    @Schema(description = "合并各版本后的题目，已删除的选项、行、列带「（已删除）」；矩阵按行拆列时，只在第一列返回")
    private SurveyQuestion question;

    @Schema(description = "问卷是否有版本开启了测评，每列相同", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean evaluationEnabled;

}
