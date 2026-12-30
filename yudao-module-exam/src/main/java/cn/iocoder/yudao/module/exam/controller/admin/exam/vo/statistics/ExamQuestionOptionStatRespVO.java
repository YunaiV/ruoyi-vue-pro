package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 单题选项分布 Response VO")
@Data
public class ExamQuestionOptionStatRespVO {

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long questionId;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer questionType;

    @Schema(description = "题干", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
    private String stem;

    @Schema(description = "多媒体配置")
    private ExamQuestionDO.MediaConfig mediaConfig;

    @Schema(description = "选项列表")
    private List<ExamQuestionDO.Option> options;

    @Schema(description = "当前的标准答案，已叠加勘误")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "已出分的作答数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer answerCount;

    @Schema(description = "未作答数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer emptyCount;

    @Schema(description = "选项标识与选择人数的映射；填空、简答题为空", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<String, Integer> optionCounts;

}
