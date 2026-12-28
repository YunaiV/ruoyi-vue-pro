package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试试卷复制 Response VO")
@Data
public class ExamPaperCopyRespVO {

    @Schema(description = "新试卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "已停用或已删除的试题编号列表，需要在组卷时替换", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> invalidQuestionIds;

}
