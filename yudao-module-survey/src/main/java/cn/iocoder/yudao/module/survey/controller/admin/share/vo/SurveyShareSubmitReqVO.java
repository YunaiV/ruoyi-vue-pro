package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "匿名访问 - 公开答卷提交 Request VO")
@Data
public class SurveyShareSubmitReqVO {

    @Schema(description = "提交标识，重试时保持不变", requiredMode = Schema.RequiredMode.REQUIRED, example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    @NotNull(message = "提交标识不能为空")
    @Pattern(regexp = "^[0-9a-zA-Z-]{32,36}$", message = "提交标识格式不正确")
    private String clientAnswerId;

    @Schema(description = "打开表单时的版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "版本号不能为空")
    private Integer version;

    @Schema(description = "答案", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "答案不能为空")
    private Map<String, Object> answers;

    @Schema(description = "抽中的题目 Key，问卷开启卷内随机抽题时传回", example = "[\"q1\",\"q3\"]")
    private List<String> drawnQuestionKeys;

    @Schema(description = "渠道码；访问凭证已记录渠道码时，以凭证为准", example = "wechat")
    private String channelCode;

    @Schema(description = "外部透传参数", example = "order-1024")
    private String ext;

    @Schema(description = "作答用时，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    @NotNull(message = "作答用时不能为空")
    @Min(value = 0, message = "作答用时不能小于 0")
    private Integer duration;

    @Schema(description = "是否为答题限时结束，或切屏达到上限后的自动提交，为空表示否；仅问卷设置了答题限时或切屏上限时生效", example = "false")
    private Boolean autoSubmit;

    @Schema(description = "作答期间切屏次数；仅问卷开启切屏监测时记录", example = "0")
    @Min(value = 0, message = "切屏次数不能小于 0")
    @Max(value = 9999, message = "切屏次数不能大于 9999")
    private Integer switchScreenCount = 0;

    @Schema(description = "短信验证码，Key 为手机号题的 Key；题目开启短信验证码校验时必填", example = "{\"q_mobile\":\"1024\"}")
    private Map<String, String> smsCodes;

    @Schema(description = "滑块验证凭证", example = "PfcH6mgr8tpXuMWFjvW6YVaqrswIuwmWI5dsVZSg7sGpWtDCUbHuDEXl3cFB1+VvCC/rAkSwK8Fad52FSuncVg==")
    private String captchaVerification;

    @Schema(description = "设备标识，请求没有携带设备 Cookie 时使用", example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    @Size(max = 64, message = "设备标识长度不能超过 64 个字符")
    private String deviceId;

}
