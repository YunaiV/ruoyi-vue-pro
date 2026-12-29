package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷名额批量更新 Request VO")
@Data
public class SurveyOptionQuotaUpdateListReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "名额编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2]")
    @NotEmpty(message = "名额编号列表不能为空")
    @Size(max = 500, message = "单次最多更新 500 个名额")
    private List<Long> ids;

    @Schema(description = "名额上限，0 表示关闭", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "名额上限不能为空")
    @Min(value = 0, message = "名额上限不能小于 0")
    @Max(value = 1000000, message = "名额上限不能大于 1000000")
    private Integer limitCount;

    @Schema(description = "满额策略，参见 SurveyQuotaFullStrategyEnum 枚举；为空时不修改", example = "1")
    @InEnum(SurveyQuotaFullStrategyEnum.class)
    private Integer fullStrategy;

}
