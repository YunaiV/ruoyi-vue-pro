package cn.iocoder.yudao.module.hrm.controller.admin.portal.salary.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - HRM 员工端工资条项 Response VO")
@Data
public class HrmPortalSalarySlipOptionRespVO {

    @Schema(description = "员工端薪资工资条选项名称", example = "基本工资")
    private String name;

    @Schema(description = "员工端薪资工资条选项类型，参见 HrmSalarySlipTemplateOptionTypeEnum 枚举", example = "2")
    private Integer type;

    @Schema(description = "编码", example = "10101")
    private Integer code;

    @Schema(description = "值", example = "10000.00")
    private BigDecimal value;

    @Schema(description = "备注", example = "核心业绩指标")
    private String remark;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "子工资条项")
    private List<HrmPortalSalarySlipOptionRespVO> children;

}
