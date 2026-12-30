package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试试题 AI 生成解析 Request VO")
@Data
public class ExamQuestionAiAnalysisReqVO {

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "题型不能为空")
    @InEnum(ExamQuestionTypeEnum.class)
    private Integer type;

    @Schema(description = "题干的纯文本", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
    @NotBlank(message = "题干不能为空")
    @Size(max = 5000, message = "题干不能超过 5000 个字符")
    private String stem;

    @Schema(description = "选项列表，用于单选、多选")
    @Size(max = 8, message = "选项不能超过 8 个")
    private List<ExamQuestionDO.@NotNull(message = "选项不能为空") Option> options;

    @Schema(description = "标准答案的文本摘要", example = "B")
    @Size(max = 2000, message = "标准答案不能超过 2000 个字符")
    private String standardAnswerText;

}
