package cn.iocoder.yudao.module.survey.controller.admin.group.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷分组 Response VO")
@Data
public class SurveyGroupRespVO {

    @Schema(description = "分组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "上级分组编号，0 表示顶级", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long parentId;

    @Schema(description = "分组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户调研")
    private String name;

    @Schema(description = "显示排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "问卷数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer surveyCount;

}
