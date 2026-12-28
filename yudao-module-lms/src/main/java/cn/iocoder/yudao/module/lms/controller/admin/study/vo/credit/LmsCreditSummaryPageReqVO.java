package cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 年度学分汇总分页 Request VO")
@Data
public class LmsCreditSummaryPageReqVO extends PageParam {

    @Schema(description = "归属年度", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026")
    @NotNull(message = "归属年度不能为空")
    @Min(value = 2000, message = "归属年度不能小于 2000")
    @Max(value = 2100, message = "归属年度不能大于 2100")
    private Integer creditYear;

    @Schema(description = "是否按部门汇总，默认按个人汇总", example = "false")
    private Boolean groupByDept;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

}
