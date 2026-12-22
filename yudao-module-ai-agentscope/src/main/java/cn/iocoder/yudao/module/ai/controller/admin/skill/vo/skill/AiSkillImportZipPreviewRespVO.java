package cn.iocoder.yudao.module.ai.controller.admin.skill.vo.skill;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 技能 ZIP 导入的解析结果 Response VO")
@Data
public class AiSkillImportZipPreviewRespVO {

    @Schema(description = "技能名称，取自 SKILL.md 头信息", requiredMode = Schema.RequiredMode.REQUIRED, example = "sql-daily-report")
    private String name;

    @Schema(description = "技能简介，取自 SKILL.md 头信息的 description", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "根据业务问题生成 SQL 并输出日报表格")
    private String description;

    @Schema(description = "版本，取自 SKILL.md 头信息的 version；没有写时按新建返回默认版本，实际覆盖导入时保留原版本",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1.2.0")
    private String version;

    @Schema(description = "文件数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Integer fileCount;

    @Schema(description = "目录数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer directoryCount;

    @Schema(description = "SKILL.md 的内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "---\nname: order-analysis\ndescription: 订单统计口径与报表格式\n---\n\n# 订单统计\n")
    private String content;

    @Schema(description = "我是否已有同名技能，名称精确匹配（区分大小写）", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean exists;

}
