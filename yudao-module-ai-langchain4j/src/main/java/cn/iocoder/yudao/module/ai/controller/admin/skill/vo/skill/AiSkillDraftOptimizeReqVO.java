package cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 技能 SKILL.md 草稿优化 Request VO")
@Data
public class AiSkillDraftOptimizeReqVO {

    @Schema(description = "技能编号，必须是自己的技能", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "技能编号不能为空")
    private Long skillId;

    @Schema(description = "优化方向", example = "补充输出格式，精简步骤")
    @Size(max = 2000, message = "优化方向长度不能超过 2000 个字符")
    private String requirement;

    @Schema(description = "编辑器中的当前 SKILL.md 内容（含未保存的修改）", requiredMode = Schema.RequiredMode.REQUIRED, example = "---\nname: order-analysis\ndescription: 订单统计口径与报表格式\n---\n\n# 订单统计\n")
    @NotBlank(message = "当前 SKILL.md 内容不能为空")
    @Size(max = 262144, message = "当前内容过长")
    private String content;

}
