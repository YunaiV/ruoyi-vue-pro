package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 问卷公开查询更新 Request VO")
@Data
public class SurveySettingUpdatePublicQueriesReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "公开查询列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "公开查询列表不能为空")
    @Size(max = 10, message = "最多添加 10 个公开查询")
    @Valid
    private List<PublicQuery> publicQueries;

    @Schema(description = "公开查询")
    @Data
    public static class PublicQuery {

        @Schema(description = "查询码，新增时为空", example = "aB3dE6gH_a1b2c3d4e5")
        private String queryCode;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "报名查询")
        @NotBlank(message = "公开查询名称不能为空")
        @Size(max = 50, message = "公开查询名称长度不能超过 50 个字符")
        private String name;

        @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @NotNull(message = "是否启用不能为空")
        private Boolean enabled;

        @Schema(description = "查询密码，缺省时不修改，空串时清除", example = "123456")
        @Size(max = 32, message = "查询密码长度不能超过 32 个字符")
        private String password;

        @Schema(description = "开始时间")
        private LocalDateTime startTime;

        @Schema(description = "结束时间")
        private LocalDateTime endTime;

        @Schema(description = "查询条件题", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"q1\"]")
        @NotNull(message = "查询条件题不能为空")
        @Size(min = 1, max = 3, message = "查询条件题须为 1 至 3 道")
        private List<String> conditionKeys;

        @Schema(description = "字段权限，Key 为题目 Key，Value 参见 SurveyPublicQueryFieldPermissionEnum 枚举；查询条件题不能设为可修改",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":1}")
        @NotNull(message = "字段权限不能为空")
        private Map<String, Integer> fields;

        @Schema(description = "是否允许自助修改；允许时须至少 2 道条件题或设置查询密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        @NotNull(message = "是否允许修改不能为空")
        private Boolean allowUpdate;

        @AssertTrue(message = "公开查询的开始时间必须早于结束时间")
        @JsonIgnore
        public boolean isTimeValid() {
            return startTime == null || endTime == null || startTime.isBefore(endTime);
        }

    }

}
