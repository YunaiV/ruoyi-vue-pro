package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷预约时段批量生成 Response VO")
@Data
public class SurveyOptionQuotaCreateBookingListRespVO {

    @Schema(description = "新增数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
    private Integer created = 0;

    @Schema(description = "更新数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer updated = 0;

    @Schema(description = "跳过数量，包含已开始的时段", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer skipped = 0;

}
