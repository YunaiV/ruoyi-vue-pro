package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考生端的刷题作答 Request VO")
@Data
public class ExamPracticeAnswerReqVO {

    @Schema(description = "刷题分组 UUID", requiredMode = Schema.RequiredMode.REQUIRED, example = "b2f1")
    @NotNull(message = "刷题分组 UUID 不能为空")
    @Pattern(regexp = "[0-9a-f]{32}", message = "刷题分组 UUID 格式不正确")
    private String groupUuid;

    @Schema(description = "模式，参见 ExamPracticeModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模式不能为空")
    @InEnum(ExamPracticeModeEnum.class)
    private Integer mode;

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试题编号不能为空")
    private Long questionId;

    @Schema(description = "作答：选择、判断为选项标识；填空为每个空的内容；简答的第 1 个元素为正文", example = "A")
    @Size(max = 50, message = "作答内容不能超过 50 项")
    private List<@Size(max = 10000, message = "作答内容长度不能超过 10000 个字符") String> userAnswer;

    @Schema(description = "用时，单位：秒", example = "12")
    @Min(value = 0, message = "用时不能小于 0")
    @Max(value = 86400, message = "用时不能超过 1 天")
    private Integer durationSeconds;

}
