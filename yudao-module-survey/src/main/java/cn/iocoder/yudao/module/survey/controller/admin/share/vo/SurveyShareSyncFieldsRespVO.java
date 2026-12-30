package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "匿名访问 - 数据同步 API 的题目字段 Response VO")
@Data
public class SurveyShareSyncFieldsRespVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long surveyId;

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    private String code;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "满意度调查")
    private String title;

    @Schema(description = "线上版本号，尚未发布时为空", example = "3")
    private Integer version;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "题目字段，覆盖历史版本已删除的题目；尚未发布时为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Field> fields;

    @Schema(description = "题目字段")
    @Data
    public static class Field {

        @Schema(description = "题目 Key，对应答卷中答案的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
        private String key;

        @Schema(description = "标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您的性别")
        private String title;

        @Schema(description = "题型，参见 SurveyQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "radio")
        private String type;

        @Schema(description = "是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean removed;

        @Schema(description = "选项，已删除的带「（已删除）」", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Option> options;

        @Schema(description = "矩阵行，已删除的带「（已删除）」", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Option> rows;

        @Schema(description = "矩阵列、填空项或子表单的子题，已删除的带「（已删除）」", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Option> cols;

    }

    @Schema(description = "选项、行或列")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Option {

        @Schema(description = "值，对应答案中的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        private String value;

        @Schema(description = "文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "男")
        private String label;

    }

}
