package cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 技能 SKILL.md 草稿生成/优化 Request VO")
@Data
public class AiSkillDraftReqVO {

    @Schema(description = "技能编号，必须是自己的技能", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "技能编号不能为空")
    private Long skillId;

    @Schema(description = "需求或优化方向", example = "分析订单统计口径，输出日报表格式")
    @Size(max = 2000, message = "需求长度不能超过 2000 个字符")
    private String requirement;

    @Schema(description = "编辑器中的当前 SKILL.md 内容；不为空时按“优化”处理，为空时按“生成”处理")
    @Size(max = 262144, message = "当前内容过长")
    private String content;

}
