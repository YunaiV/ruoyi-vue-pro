package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷投放渠道更新 Request VO")
@Data
public class SurveySettingUpdateChannelsReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "投放渠道，空列表时清空", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "投放渠道不能为空")
    @Size(max = 50, message = "最多添加 50 个投放渠道")
    @Valid
    private List<Channel> channels;

    @Schema(description = "投放渠道")
    @Data
    public static class Channel {

        @Schema(description = "渠道码", requiredMode = Schema.RequiredMode.REQUIRED, example = "wechat")
        @NotNull(message = "渠道码不能为空")
        @Pattern(regexp = "^[a-z0-9_-]{2,16}$", message = "渠道码须为 2 至 16 位小写字母、数字、下划线或短横线")
        private String code;

        @Schema(description = "渠道名", requiredMode = Schema.RequiredMode.REQUIRED, example = "公众号")
        @NotBlank(message = "渠道名不能为空")
        @Size(max = 50, message = "渠道名长度不能超过 50 个字符")
        private String name;

        @Schema(description = "是否启用，不传时启用", example = "true")
        private Boolean enabled;

    }

}
