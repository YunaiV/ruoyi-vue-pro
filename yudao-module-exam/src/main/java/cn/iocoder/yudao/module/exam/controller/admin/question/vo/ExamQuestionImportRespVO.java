package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试试题导入 Response VO")
@Data
public class ExamQuestionImportRespVO {

    @Schema(description = "预检明细列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ExamQuestionImportItemRespVO> items;

    @Schema(description = "通过数，包含疑似重复", requiredMode = Schema.RequiredMode.REQUIRED, example = "49")
    private Integer validCount;

    @Schema(description = "疑似重复数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer duplicateCount;

    @Schema(description = "错误数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer errorCount;

    @Schema(description = "实际导入数，预检时为 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "47")
    private Integer importCount;

}
