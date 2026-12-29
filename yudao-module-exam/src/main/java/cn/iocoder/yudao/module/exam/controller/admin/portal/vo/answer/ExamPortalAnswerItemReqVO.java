package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考场单题作答 VO")
@Data
public class ExamPortalAnswerItemReqVO {

    @Schema(description = "答卷试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷试题编号不能为空")
    private Long id;

    @Schema(description = "作答：选择、判断为选项标识；填空为每个空的内容；简答的第 1 个元素为正文，其后为附件地址")
    @Size(max = 50, message = "作答内容不能超过 50 项")
    private List<@Size(max = 10000, message = "作答内容长度不能超过 10000 个字符") String> userAnswer;

    @Schema(description = "是否标记疑难", example = "false")
    private Boolean flagged;

}
