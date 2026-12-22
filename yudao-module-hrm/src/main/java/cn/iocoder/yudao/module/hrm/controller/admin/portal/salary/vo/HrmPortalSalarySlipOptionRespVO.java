package cn.iocoder.yudao.module.hrm.controller.admin.portal.salary.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - HRM 员工端工资条项 Response VO")
@Data
public class HrmPortalSalarySlipOptionRespVO {

    @Schema(description = "员工端薪资工资条选项名称")
    private String name;

    @Schema(description = "员工端薪资工资条选项类型")
    private Integer type;

    @Schema(description = "编码")
    private Integer code;

    @Schema(description = "值")
    private BigDecimal value;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "子工资条项")
    private List<HrmPortalSalarySlipOptionRespVO> children;

}
