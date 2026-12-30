package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.practice.ExamPracticeModeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 考试中心的开始刷题 Request VO")
@Data
public class ExamPortalPracticeStartReqVO {

    @Schema(description = "模式，参见 ExamPracticeModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模式不能为空")
    @InEnum(ExamPracticeModeEnum.class)
    private Integer mode;

    @Schema(description = "题库编号；错题重练、收藏专项时允许为空，表示全部错题、全部收藏的试题", example = "1024")
    private Long bankId;

    @Schema(description = "顺序练习时，是否从第 1 题重新开始", example = "false")
    private Boolean restart;

    @AssertTrue(message = "题库编号不能为空")
    @JsonIgnore
    public boolean isBankIdValid() {
        return mode == null || bankId != null || ObjUtil.equal(mode, ExamPracticeModeEnum.WRONG.getMode())
                || ObjUtil.equal(mode, ExamPracticeModeEnum.FAVORITE.getMode());
    }

}
