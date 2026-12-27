package cn.iocoder.yudao.module.survey.controller.admin.group.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 问卷分组创建/修改 Request VO")
@Data
public class SurveyGroupSaveReqVO {

    @Schema(description = "分组编号", example = "1024")
    private Long id;

    @Schema(description = "上级分组编号，0 表示顶级", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "上级分组不能为空")
    @Min(value = 0, message = "上级分组不正确")
    private Long parentId;

    @Schema(description = "分组名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户调研")
    @NotBlank(message = "分组名称不能为空")
    @Size(max = 50, message = "分组名称长度不能超过 50 个字符")
    private String name;

    @Schema(description = "显示排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "显示排序不能为空")
    @Min(value = 0, message = "显示排序不能小于 0")
    private Integer sort;

}
