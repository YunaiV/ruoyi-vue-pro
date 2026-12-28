package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考试试题分页 Request VO")
@Data
public class ExamQuestionPageReqVO extends PageParam {

    @Schema(description = "题库编号", example = "1024")
    private Long bankId;

    @Schema(description = "题干关键字", example = "灭火器")
    private String stem;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", example = "1")
    @InEnum(ExamQuestionTypeEnum.class)
    private Integer type;

    @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举", example = "2")
    @InEnum(ExamQuestionDifficultyEnum.class)
    private Integer difficulty;

    @Schema(description = "知识点编号，包含它的全部下级", example = "1024")
    private Long knowledgeId;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
