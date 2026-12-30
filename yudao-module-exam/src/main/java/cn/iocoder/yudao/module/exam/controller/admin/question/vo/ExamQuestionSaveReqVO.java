package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考试试题新增/修改 Request VO")
@Data
public class ExamQuestionSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "题库编号不能为空")
    private Long bankId;

    @Schema(description = "知识点编号，0 表示未关联", example = "1024")
    private Long knowledgeId;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "题型不能为空")
    @InEnum(ExamQuestionTypeEnum.class)
    private Integer type;

    @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "难度不能为空")
    @InEnum(ExamQuestionDifficultyEnum.class)
    private Integer difficulty;

    @Schema(description = "题干，填空题用 ___ 表示空位", requiredMode = Schema.RequiredMode.REQUIRED, example = "火警电话是？")
    @NotBlank(message = "题干不能为空")
    private String stem;

    @Schema(description = "选项列表，用于单选、多选")
    private List<ExamQuestionDO.Option> options;

    @Schema(description = "标准答案", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "标准答案不能为空")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "判分规则")
    private ExamQuestionDO.ScoreRule scoreRule;

    @Schema(description = "多媒体配置，包含题干音频、视频与听力播放上限")
    private ExamQuestionDO.MediaConfig mediaConfig;

    @Schema(description = "答案解析", example = "火警电话为 119")
    private String analysis;

    @Schema(description = "是否允许上传附件，用于简答", example = "false")
    private Boolean allowAttachment;

    @Schema(description = "默认分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "默认分值不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "默认分值必须大于 0")
    @DecimalMax(value = "1000", message = "默认分值不能大于 1000")
    @Digits(integer = 4, fraction = 2, message = "默认分值最多保留 2 位小数")
    private BigDecimal defaultScore;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
