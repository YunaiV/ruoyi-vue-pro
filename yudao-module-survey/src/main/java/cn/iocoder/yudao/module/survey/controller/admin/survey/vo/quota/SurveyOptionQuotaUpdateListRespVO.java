package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 问卷名额批量更新 Response VO")
@Data
public class SurveyOptionQuotaUpdateListRespVO {

    @Schema(description = "更新数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer updated = 0;

    @Schema(description = "已占用数量大于新上限的名额，未更新", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Conflict> conflicts = new ArrayList<>();

    @Schema(description = "冲突的名额")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Conflict {

        @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
        private String questionKey;
        @Schema(description = "名额类型，参见 SurveyOptionQuotaTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;
        @Schema(description = "名额项 Key，选项为选项 Key，矩阵格为行 Key:列 Key，预约时段为 yyyyMMdd:HHmm-HHmm", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        private String itemKey;

        @Schema(description = "已占用数量", example = "20")
        private Integer usedCount;

    }

}
