package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷名额批量新增 Request VO")
@Data
public class SurveyOptionQuotaCreateListReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "名额列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "名额列表不能为空")
    @Size(max = 500, message = "单次最多新增 500 个名额")
    @Valid
    private List<Item> items;

    @Schema(description = "名额")
    @Data
    public static class Item {

        @Schema(description = "题目 Key，交叉配额为题目 A 的 Key|题目 B 的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
        @NotEmpty(message = "题目不能为空")
        private String questionKey;

        @Schema(description = "名额项 Key，选择题为选项 Key，矩阵题为行 Key:列 Key，交叉配额为选项 A 的 Key|选项 B 的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        @NotEmpty(message = "名额项不能为空")
        private String itemKey;

        @Schema(description = "名额上限，0 表示关闭", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        @NotNull(message = "名额上限不能为空")
        @Min(value = 0, message = "名额上限不能小于 0")
        @Max(value = 1000000, message = "名额上限不能大于 1000000")
        private Integer limitCount;

        @Schema(description = "满额策略，参见 SurveyQuotaFullStrategyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "满额策略不能为空")
        @InEnum(SurveyQuotaFullStrategyEnum.class)
        private Integer fullStrategy;

    }

}
