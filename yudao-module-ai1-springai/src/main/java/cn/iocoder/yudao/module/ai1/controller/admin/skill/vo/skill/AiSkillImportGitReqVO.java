package cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "管理后台 - AI 技能从 Git 导入 Request VO")
@Data
public class AiSkillImportGitReqVO {

    @Schema(description = "仓库地址，只支持 http / https；填写访问令牌时只支持 https", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://github.com/yudaocode/ai-skills.git")
    @NotBlank(message = "仓库地址不能为空")
    @Size(max = 500, message = "仓库地址不能超过 500 个字符")
    private String url;

    @Schema(description = "分支；为空时取仓库的默认分支", example = "main")
    @Size(max = 200, message = "分支不能超过 200 个字符")
    private String branch;

    @Schema(description = "子目录；为空表示仓库根目录，该目录下需包含 SKILL.md", example = "skills/sql-daily-report")
    @Size(max = 500, message = "子目录不能超过 500 个字符")
    private String directory;

    @Schema(description = "访问令牌；私有仓库填写，仓库地址需为 https，只用于本次拉取，不保存", example = "glpat-xxx")
    @Size(max = 500, message = "访问令牌不能超过 500 个字符")
    @ToString.Exclude // 不写入日志
    private String token;

    @Schema(description = "我已有同名技能时是否覆盖；不覆盖时新建一个", example = "true")
    private Boolean overwrite;

}
