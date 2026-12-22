package cn.iocoder.yudao.module.hrm.controller.admin.salary.vo.monthrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - HRM 薪资核算准备 Response VO")
@Data
public class HrmSalaryPayrollReadinessRespVO {

    @Schema(description = "工资表编号", example = "1024")
    private Long monthRecordId;

    @Schema(description = "标题", example = "2026 年 7 月工资表")
    private String title;

    @Schema(description = "年份", example = "2026")
    private Integer year;

    @Schema(description = "月份", example = "7")
    private Integer month;

    @Schema(description = "开始日期")
    private LocalDateTime startTime;

    @Schema(description = "结束日期")
    private LocalDateTime endTime;

    @Schema(description = "社保年月", example = "2026-07")
    private String socialSecurityYearMonth;

    @Schema(description = "计薪员工人数", example = "10")
    private Long payrollEmployeeCount;

    @Schema(description = "已定薪员工人数", example = "10")
    private Long salaryEmployeeCount;

    @Schema(description = "未定薪员工人数", example = "10")
    private Long noSalaryEmployeeCount;

    @Schema(description = "未分配薪资组员工人数", example = "10")
    private Long noSalaryGroupEmployeeCount;

    @Schema(description = "异动员工人数", example = "10")
    private Long changeEmployeeCount;

    @Schema(description = "变更类型数量映射")
    private Map<Integer, Long> changeTypeCountMap;

    @Schema(description = "未定薪员工列表")
    private List<Employee> noSalaryEmployees;
    @Schema(description = "未分配薪资组员工列表")
    private List<Employee> noSalaryGroupEmployees;

    @Schema(description = "管理后台 - HRM 薪资核算准备员工 Response VO")
    @Data
    public static class Employee {

        @Schema(description = "员工编号", example = "1024")
        private Long employeeId;

        @Schema(description = "员工姓名", example = "张三")
        private String employeeName;

        @Schema(description = "工号", example = "HRM001")
        private String jobNumber;

        @Schema(description = "部门编号", example = "100")
        private Long deptId;

        @Schema(description = "部门名称", example = "研发部")
        private String deptName;

        @Schema(description = "职位名称", example = "Java 工程师")
        private String postName;

        @Schema(description = "入职状态", example = "1")
        private Integer entryStatus;

        @Schema(description = "员工状态", example = "1")
        private Integer status;

        @Schema(description = "入职时间")
        private LocalDateTime entryTime;

    }

}
