package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学员签到 Request VO")
@Data
public class LmsPortalSignInReqVO {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "排课编号不能为空")
    private Long scheduleId;

    @Schema(description = "6 位数字口令，扫码时由二维码带出", requiredMode = Schema.RequiredMode.REQUIRED, example = "102938")
    @NotBlank(message = "签到口令不能为空")
    @Pattern(regexp = "^\\d{6}$", message = "签到口令必须为 6 位数字")
    private String code;

}
