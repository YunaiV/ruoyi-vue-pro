package cn.iocoder.yudao.module.mes.controller.admin.cal.team.vo.member;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - MES 班组成员分页 Request VO")
@Data
public class MesCalTeamMemberPageReqVO extends PageParam {

    @Schema(description = "班组编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "201")
    @NotNull(message = "班组编号不能为空")
    private Long teamId;

}
