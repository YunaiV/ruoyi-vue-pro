package cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 技能新增/修改 Request VO")
@Data
public class AiSkillSaveReqVO {

    @Schema(description = "技能编号", example = "1024")
    private Long id;

    @Schema(description = "技能名称，创建后不可修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "order-analysis")
    @NotEmpty(message = "技能名称不能为空")
    @Size(max = 100, message = "技能名称长度不能超过 100 个字符")
    @Pattern(regexp = "^[A-Za-z0-9]+(-[A-Za-z0-9]+)*$", message = "技能名称仅支持英文字母、数字、中划线，且不能以中划线开头或结尾")
    private String name;

    @Schema(description = "技能简介，给人阅读；创建时同时作为 SKILL.md 头信息 description 的初始值，之后互不联动", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "订单统计口径与报表格式")
    @NotBlank(message = "技能简介不能为空")
    @Size(max = 1024, message = "技能简介长度不能超过 1024 个字符")
    private String description;

    @Schema(description = "版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.0.0")
    @NotEmpty(message = "版本不能为空")
    @Size(max = 32, message = "版本长度不能超过 32 个字符")
    private String version;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
