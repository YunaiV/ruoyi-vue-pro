package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.correction;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 试题勘误结果 Response VO")
@Data
public class ExamCorrectionResultRespVO {

    @Schema(description = "重新判分的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "97")
    private Integer totalCount = 0;

    @Schema(description = "分数上升的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
    private Integer upCount = 0;

    @Schema(description = "分数下降的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "11")
    private Integer downCount = 0;

    @Schema(description = "处理失败的答卷数；可以重新执行，不会重复计分", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer failCount = 0;

}
