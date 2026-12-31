package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import cn.hutool.core.collection.CollUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Set;

@Schema(description = "管理后台 - 问卷内部员工批量添加 Request VO")
@Data
public class SurveyRespondentCreateUserListReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "用户编号列表", example = "[1, 2]")
    private Set<Long> userIds;

    @Schema(description = "部门编号列表，包含下级部门", example = "[100]")
    @Size(max = 500, message = "单次最多选择 500 个部门")
    private Set<Long> deptIds;

    @Schema(description = "岗位编号列表", example = "[1]")
    @Size(max = 500, message = "单次最多选择 500 个岗位")
    private Set<Long> postIds;

    @Schema(description = "角色编号列表", example = "[1]")
    @Size(max = 500, message = "单次最多选择 500 个角色")
    private Set<Long> roleIds;

    @AssertTrue(message = "用户、部门、岗位、角色至少选择一项")
    @JsonIgnore
    public boolean isRangeValid() {
        return CollUtil.isNotEmpty(userIds) || CollUtil.isNotEmpty(deptIds)
                || CollUtil.isNotEmpty(postIds) || CollUtil.isNotEmpty(roleIds);
    }

}
