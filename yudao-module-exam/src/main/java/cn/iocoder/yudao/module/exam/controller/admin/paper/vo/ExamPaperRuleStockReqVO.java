package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试试卷抽题余量试算 Request VO")
@Data
public class ExamPaperRuleStockReqVO {

    @Schema(description = "抽题规则列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "抽题规则列表不能为空")
    @Size(max = 100, message = "抽题规则不能超过 100 条")
    @Valid
    private List<ExamPaperComposeSaveReqVO.Rule> rules;

    @Schema(description = "固定试题编号列表，不参与随机抽题", example = "1,2")
    @Size(max = 300, message = "固定试题数量不能超过 300 道")
    private List<Long> questionIds;

}
