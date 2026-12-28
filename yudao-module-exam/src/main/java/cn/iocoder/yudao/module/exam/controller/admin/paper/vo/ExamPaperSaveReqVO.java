package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 考试试卷新增/修改 Request VO")
@Data
public class ExamPaperSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "试卷名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全考核卷")
    @NotBlank(message = "试卷名称不能为空")
    @Size(max = 128, message = "试卷名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "1024")
    private Long categoryId;

    @Schema(description = "建议作答时长，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    @NotNull(message = "建议作答时长不能为空")
    @Min(value = 1, message = "建议作答时长不能小于 1 分钟")
    @Max(value = 1440, message = "建议作答时长不能大于 1440 分钟")
    private Integer suggestMinutes;

    @Schema(description = "试卷说明", example = "请认真作答")
    @Size(max = 500, message = "试卷说明长度不能超过 500 个字符")
    private String remark;

}
