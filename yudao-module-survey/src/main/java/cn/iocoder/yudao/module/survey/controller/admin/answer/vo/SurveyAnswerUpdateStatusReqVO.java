package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 答卷状态更新 Request VO")
@Data
public class SurveyAnswerUpdateStatusReqVO {

    @Schema(description = "答卷编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "答卷编号列表不能为空")
    @Size(max = 100, message = "单次最多处理 100 份答卷")
    private List<@NotNull(message = "答卷编号不能为空") Long> ids;

    @Schema(description = "状态，参见 SurveyAnswerStatusEnum 枚举；1 为恢复，2 为作废",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "状态不能为空")
    @InEnum(value = SurveyAnswerStatusEnum.class, message = "状态必须是 {value}")
    private Integer status;

    @Schema(description = "备注；作废时必填，填写作废原因", example = "重复提交")
    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;

    @AssertTrue(message = "只能作废或恢复答卷")
    @JsonIgnore
    public boolean isStatusValid() {
        return !SurveyAnswerStatusEnum.SCREENED.getStatus().equals(status);
    }

    @AssertTrue(message = "作废原因不能为空")
    @JsonIgnore
    public boolean isRemarkValid() {
        return !SurveyAnswerStatusEnum.INVALID.getStatus().equals(status) || StrUtil.isNotBlank(remark);
    }

}
