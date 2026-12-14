package cn.iocoder.yudao.module.ai1.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

// TODO @AI：是不是叫 GitRespVO 更合理噢？
@Schema(description = "管理后台 - AI 技能从 Git 导入 Response VO")
@Data
public class AiSkillImportRespVO {

    @Schema(description = "技能编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "技能名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "sql-daily-report")
    private String name;

    @Schema(description = "导入的文件数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Integer fileCount;

    @Schema(description = "没有导入的文件数量：类型不支持、符号链接、子模块", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer skippedCount;

    @Schema(description = "没有导入的文件路径，最多列出 50 条", example = "[\"scripts/run_sql.py\"]")
    private List<String> skippedPaths;

}
