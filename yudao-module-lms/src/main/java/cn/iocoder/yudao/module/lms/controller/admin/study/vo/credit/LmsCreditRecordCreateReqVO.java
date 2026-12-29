package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 学分调整 Request VO")
@Data
public class LmsCreditRecordCreateReqVO {

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "学员用户编号不能为空")
    private Long userId;

    @Schema(description = "学分，正数为增加，负数为扣减，不允许为 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "学分不能为空")
    @Digits(integer = 4, fraction = 2, message = "学分最多 4 位整数、2 位小数")
    private BigDecimal credit;

    @Schema(description = "归属年度", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026")
    @NotNull(message = "归属年度不能为空")
    @Min(value = 2000, message = "归属年度不能小于 2000")
    @Max(value = 2100, message = "归属年度不能大于 2100")
    private Integer creditYear;

    @Schema(description = "获得时间，为空时使用当前时间")
    private LocalDateTime gainTime;

    @Schema(description = "调整说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "外部认证培训")
    @NotBlank(message = "调整说明不能为空")
    @Size(max = 255, message = "调整说明长度不能超过 255 个字符")
    private String remark;

    @AssertTrue(message = "调整的学分不能为 0")
    @JsonIgnore
    public boolean isCreditValid() {
        return credit == null || credit.signum() != 0;
    }

}
