package cn.iocoder.yudao.module.ai1.controller.admin.model.vo.model;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelInputModalityEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Schema(description = "管理后台 - AI 模型新增/修改 Request VO")
@Data
public class AiModelSaveReqVO {

    @Schema(description = "编号", example = "2630")
    private Long id;

    @Schema(description = "模型供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "22042")
    @NotNull(message = "模型供应商编号不能为空")
    private Long providerId;

    @Schema(description = "模型名字", requiredMode = Schema.RequiredMode.REQUIRED, example = "DeepSeek V4 Pro")
    @NotEmpty(message = "模型名字不能为空")
    @Size(max = 64, message = "模型名字不能超过 64 个字符")
    private String name;

    @Schema(description = "模型简介", example = "通用推荐")
    @Size(max = 255, message = "模型简介不能超过 255 个字符")
    private String description;

    @Schema(description = "模型图标地址", example = "https://www.iocoder.cn/suno.png")
    @Size(max = 1024, message = "模型图标地址不能超过 1024 个字符")
    private String iconUrl;

    @Schema(description = "模型标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek-v4-pro")
    @NotEmpty(message = "模型标识不能为空")
    @Size(max = 100, message = "模型标识不能超过 100 个字符")
    private String model;

    @Schema(description = "模型平台，参见 AiPlatformEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "OPENAI")
    @NotEmpty(message = "模型平台不能为空")
    @InEnum(AiPlatformEnum.class)
    private String platform;

    @Schema(description = "模型类型，参见 AiModelTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模型类型不能为空")
    @InEnum(AiModelTypeEnum.class)
    private Integer type;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排序不能为空")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @InEnum(CommonStatusEnum.class)
    @NotNull(message = "状态不能为空")
    private Integer status;

    @Schema(description = "温度参数", example = "1")
    @DecimalMin(value = "0", message = "温度参数不能小于 0")
    @DecimalMax(value = "2", message = "温度参数不能大于 2")
    private Double temperature;

    @Schema(description = "核采样参数 Top-P；仅对话模型使用，为空时使用厂商默认值", example = "0.9")
    @DecimalMin(value = "0", message = "Top-P 不能小于 0")
    @DecimalMax(value = "1", message = "Top-P 不能大于 1")
    private Double topP;

    @Schema(description = "Top-K 候选词采样参数；仅对话模型使用，为空时使用厂商默认值", example = "40")
    @Min(value = 1, message = "Top-K 不能小于 1")
    private Integer topK;

    @Schema(description = "上下文窗口 Token 数；仅对话模型使用，必填且大于 0", example = "128000")
    private Integer contextTokens;

    @Schema(description = "输出 Token 上限；对话模型必填且大于 0、小于上下文窗口", example = "16384")
    @Min(value = 0, message = "输出 Token 上限不能小于 0")
    private Integer maxOutputTokens;

    @Schema(description = "输入模态数组，参见 AiModelInputModalityEnum 枚举", example = "[\"text\", \"image\"]")
    @InEnum(AiModelInputModalityEnum.class)
    private List<String> inputModalities;

    @Schema(description = "思考配置；null 或 levels 为 [] 表示不配置，修改时清空", example = "{\"levels\":[{\"level\":\"off\",\"options\":{\"thinking\":{\"type\":\"disabled\"}}}],\"defaultLevel\":\"off\"}")
    @Valid
    private ReasoningConfig reasoningConfig;

    @Schema(name = "AiModelReasoningConfigSaveReqVO", description = "管理后台 - AI 模型思考配置")
    @Data
    public static class ReasoningConfig {

        @Schema(description = "档位数组，从低到高；[] 表示清空", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "思考档位数组不能为空，清空请传 []")
        @Valid
        private List<@NotNull(message = "思考档位不能为空") ReasoningLevel> levels;

        @Schema(description = "默认档位，必须在档位数组中；清空时不传", example = "off")
        private String defaultLevel;

        /**
         * 校验档位值唯一
         */
        @AssertTrue(message = "思考档位值不能重复")
        @JsonIgnore
        public boolean isLevelsUnique() {
            if (CollUtil.isEmpty(levels)) {
                return true;
            }
            Set<String> names = new HashSet<>();
            for (ReasoningLevel level : levels) {
                if (level != null && level.getLevel() != null && !names.add(level.getLevel())) {
                    return false;
                }
            }
            return true;
        }

        /**
         * 校验默认档位：清空时不能提交，配置时必须在档位数组中
         */
        @AssertTrue(message = "默认思考档位必须在档位数组中；清空时不能提交默认档位")
        @JsonIgnore
        public boolean isDefaultLevelValid() {
            if (CollUtil.isEmpty(levels)) {
                return StrUtil.isEmpty(defaultLevel);
            }
            if (StrUtil.isEmpty(defaultLevel)) {
                return false;
            }
            for (ReasoningLevel level : levels) {
                if (level != null && defaultLevel.equals(level.getLevel())) {
                    return true;
                }
            }
            return false;
        }

    }

    @Schema(name = "AiModelReasoningLevelSaveReqVO", description = "管理后台 - AI 模型思考档位")
    @Data
    public static class ReasoningLevel {

        @Schema(description = "档位值，off 表示关闭思考", requiredMode = Schema.RequiredMode.REQUIRED, example = "off")
        @NotNull(message = "思考档位值不能为空")
        @Pattern(regexp = "^[a-z0-9_-]{1,32}$", message = "思考档位值只能包含小写字母、数字、下划线、中划线，长度 1~32")
        private String level;

        @Schema(description = "思考参数，JSON 对象，任意层级都不允许 null", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "{\"thinking\":{\"type\":\"disabled\"}}")
        @NotNull(message = "思考参数不能为空")
        private Map<String, Object> options;

        /**
         * 校验思考参数不包含 null：对象的值、数组的元素都不允许为 null
         */
        @AssertTrue(message = "思考参数不能包含 null")
        @JsonIgnore
        public boolean isOptionsNonNull() {
            return options == null || isNonNull(options);
        }

        private static boolean isNonNull(Object value) {
            if (value == null) {
                return false;
            }
            if (value instanceof Map) {
                for (Object item : ((Map<?, ?>) value).values()) {
                    if (!isNonNull(item)) {
                        return false;
                    }
                }
            } else if (value instanceof List) {
                for (Object item : (List<?>) value) {
                    if (!isNonNull(item)) {
                        return false;
                    }
                }
            }
            return true;
        }

    }

}