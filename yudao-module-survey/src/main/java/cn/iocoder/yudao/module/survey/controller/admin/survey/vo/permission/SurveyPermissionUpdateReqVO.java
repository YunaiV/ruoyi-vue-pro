package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷协作者更新 Request VO")
@Data
public class SurveyPermissionUpdateReqVO {

    @Schema(description = "权限编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "权限编号不能为空")
    private Long id;

    @Schema(description = "权限级别，参见 SurveyPermissionLevelEnum 枚举；只能是只读或读写", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    @NotNull(message = "权限级别不能为空")
    @InEnum(SurveyPermissionLevelEnum.class)
    private Integer level;

    @AssertTrue(message = "协作者的权限级别只能是只读或读写")
    @JsonIgnore
    public boolean isLevelValid() {
        return !SurveyPermissionLevelEnum.isOwner(level);
    }

}
