package cn.iocoder.yudao.module.hrm.controller.admin.salary.vo.monthrecord.employee;

import cn.iocoder.yudao.module.hrm.controller.admin.salary.vo.option.HrmSalaryOptionValueVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - HRM 员工月度工资 Response VO")
@Data
public class HrmSalaryMonthEmployeeRecordRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "工资表编号", example = "1024")
    private Long monthRecordId;

    @Schema(description = "员工编号", example = "1024")
    private Long employeeId;

    @Schema(description = "年份", example = "2026")
    private Integer year;

    @Schema(description = "月份", example = "7")
    private Integer month;

    @Schema(description = "员工姓名", example = "张三")
    private String employeeName;

    @Schema(description = "工号", example = "HRM001")
    private String jobNumber;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;

    @Schema(description = "部门", example = "研发部门")
    private String deptName;

    @Schema(description = "职位名称", example = "Java 工程师")
    private String postName;

    @Schema(description = "计薪出勤天数", example = "21.5")
    private BigDecimal actualWorkDay;

    @Schema(description = "应出勤天数", example = "22")
    private BigDecimal needWorkDay;

    @Schema(description = "应发工资", example = "10000")
    private BigDecimal expectedPaySalary;

    @Schema(description = "应税工资", example = "7000.00")
    private BigDecimal taxableSalary;

    @Schema(description = "个人所得税", example = "300.00")
    private BigDecimal personalTax;

    @Schema(description = "实发工资", example = "8500")
    private BigDecimal realPaySalary;

    @Schema(description = "绩效系数", example = "1.00")
    private BigDecimal performanceCoefficient;

    @Schema(description = "薪资项值列表")
    private List<HrmSalaryOptionValueVO> optionValues;

}
