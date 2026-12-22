package cn.iocoder.yudao.module.promotion.controller.admin.combination.vo.recrod;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(name = "CombinationRecordSummaryVO", description = "管理后台 - 拼团记录信息统计 Response VO")
@Data
public class CombinationRecordSummaryRespVO {

    @Schema(description = "参与拼团的用户数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long userCount;

    @Schema(description = "成团数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long successCount;

    @Schema(description = "虚拟成团数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long virtualGroupCount;

}
