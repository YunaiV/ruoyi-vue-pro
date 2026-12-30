package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 阅卷流水 Response VO")
@Data
public class ExamMarkRecordRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "答卷试题编号；0 表示整份答卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerQuestionId;

    @Schema(description = "类型，参见 ExamMarkActionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer actionType;

    @Schema(description = "原得分", example = "8")
    private BigDecimal oldScore;

    @Schema(description = "新得分", requiredMode = Schema.RequiredMode.REQUIRED, example = "9")
    private BigDecimal newScore;

    @Schema(description = "评语或原因", example = "核查附件后补分")
    private String reason;

    @Schema(description = "操作人编号", example = "1")
    private Long operatorUserId;
    @Schema(description = "操作人姓名", example = "芋道")
    private String operatorUserName;

    @Schema(description = "操作时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
