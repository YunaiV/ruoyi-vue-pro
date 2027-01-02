package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 答卷核销 Request VO")
@Data
public class SurveyAnswerCheckInReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "核销码，与答卷编号二选一；忽略首尾空格与大小写", example = "CK8H3M9QWX")
    @Size(max = 32, message = "核销码长度不能超过 32 个字符")
    private String checkInCode;

    @Schema(description = "答卷编号，与核销码二选一", example = "2048")
    private Long answerId;

    @AssertTrue(message = "核销码与答卷编号必须且只能传入一个")
    @JsonIgnore
    public boolean isTargetValid() {
        return StrUtil.isBlank(checkInCode) == (answerId != null);
    }

}
