package cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

// TODO @AI：为什么独立 fill 包噢？
@Schema(description = "管理后台 - 填报名额余量 Response VO")
@Data
public class SurveyQuotaRespVO {

    @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
    private String questionKey;
    @Schema(description = "名额类型，参见 SurveyOptionQuotaTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;
    @Schema(description = "名额项 Key，选项为选项 Key，矩阵格为行 Key:列 Key，预约时段为 yyyyMMdd:HHmm-HHmm", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
    private String itemKey;

    @Schema(description = "剩余数量，题目关闭余量展示时为空", example = "10")
    private Integer remain;

    @Schema(description = "是否已满", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean full;

    @Schema(description = "预约时段是否已截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean expired;

}
