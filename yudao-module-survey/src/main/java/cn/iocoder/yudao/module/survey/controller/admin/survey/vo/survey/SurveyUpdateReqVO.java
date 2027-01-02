package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷基础信息更新 Request VO")
@Data
public class SurveyUpdateReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long id;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    @NotBlank(message = "问卷标题不能为空")
    @Size(max = 200, message = "问卷标题长度不能超过 200 个字符")
    private String title;

    @Schema(description = "问卷简介", example = "用时约 3 分钟")
    @Size(max = 1000, message = "问卷简介长度不能超过 1000 个字符")
    private String description;

    @Schema(description = "分组编号，为空表示未分组", example = "1024")
    private Long groupId;

    @Schema(description = "是否匿名，为空表示不修改", example = "false")
    private Boolean anonymous;

    @Schema(description = "标签列表")
    @Size(max = 5, message = "标签最多 5 个")
    private List<@NotBlank(message = "标签不能为空") @Size(max = 20, message = "标签长度不能超过 20 个字符")
            @Pattern(regexp = "^[^,]*$", message = "标签不能包含英文逗号") String> tags;

    @Schema(description = "编辑所基于的草稿修订号；标题、简介或匿名变化时，与最新修订号不一致则拒绝保存，为空表示不校验", example = "3")
    private Integer draftRevision;

}
