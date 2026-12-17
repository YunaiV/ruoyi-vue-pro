package cn.iocoder.yudao.module.ai1.controller.admin.safety.vo;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.ai1.enums.DictTypeConstants;
import cn.iocoder.yudao.module.ai1.enums.safety.AiSensitiveWordActionEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 敏感词配置新增/修改 Request VO")
@Data
public class AiSensitiveWordConfigSaveReqVO {

    /**
     * 单个敏感词的最大长度
     */
    public static final int WORD_MAX_LENGTH = 64;

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "分类，字典 ai1_sensitive_word_category", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    @NotNull(message = "分类不能为空")
    @InDict(type = DictTypeConstants.AI_SENSITIVE_WORD_CATEGORY, message = "分类不正确")
    private Integer category;

    @Schema(description = "配置名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "商业机密保护")
    @NotBlank(message = "配置名称不能为空")
    @Size(max = 100, message = "配置名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "描述", example = "防止泄露价格底线与客户名单")
    @Size(max = 512, message = "描述长度不能超过 512 个字符")
    private String description;

    @Schema(description = "敏感词", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"底价\", \"成本价\"]")
    @NotEmpty(message = "敏感词不能为空")
    @Size(max = 5000, message = "敏感词不能超过 5000 个")
    private List<String> words;

    @Schema(description = "命中动作，参见 AiSensitiveWordActionEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "命中动作不能为空")
    @InEnum(AiSensitiveWordActionEnum.class)
    private Integer action;

    @Schema(description = "替换文本：命中动作为替换时必填", example = "***")
    @Size(max = 64, message = "替换文本长度不能超过 64 个字符")
    private String replacement;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @AssertTrue(message = "敏感词不能为空，每个不超过 64 个字符")
    @JsonIgnore
    public boolean isWordsValid() {
        return words == null || words.stream()
                .allMatch(word -> StrUtil.isNotBlank(word) && word.trim().length() <= WORD_MAX_LENGTH);
    }

    @AssertTrue(message = "替换文本不能为空")
    @JsonIgnore
    public boolean isReplacementValid() {
        return ObjUtil.notEqual(action, AiSensitiveWordActionEnum.REPLACE.getAction()) || StrUtil.isNotBlank(replacement);
    }

}
