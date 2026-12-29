package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试试题移动题库 Request VO")
@Data
public class ExamQuestionUpdateBankReqVO {

    @Schema(description = "试题编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "1,2")
    @NotEmpty(message = "试题编号列表不能为空")
    private List<@NotNull(message = "试题编号不能为空") Long> ids;

    @Schema(description = "目标题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "目标题库编号不能为空")
    private Long bankId;

}
