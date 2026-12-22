package cn.iocoder.yudao.module.hrm.controller.admin.portal.salary.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - HRM 员工端工资条 Response VO")
@Data
public class HrmPortalSalarySlipRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "工资条记录编号", example = "1024")
    private Long sendRecordId;

    @Schema(description = "员工工资记录编号", example = "1024")
    private Long monthEmployeeRecordId;

    @Schema(description = "员工编号", example = "1024")
    private Long employeeId;

    @Schema(description = "年份", example = "2026")
    private Integer year;

    @Schema(description = "月份", example = "7")
    private Integer month;

    @Schema(description = "已读状态", example = "1")
    private Integer readStatus;

    @Schema(description = "实际工资", example = "8000.00")
    private BigDecimal realPaySalary;

    @Schema(description = "备注", example = "核心业绩指标")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "选项列表")
    private List<HrmPortalSalarySlipOptionRespVO> options;

}
