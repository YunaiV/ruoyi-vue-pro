package cn.iocoder.yudao.module.hrm.controller.admin.attendance.vo.statistics;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - HRM 员工月度考勤汇总 Response VO")
@Data
@ExcelIgnoreUnannotated
public class HrmAttendanceMonthRecordRespVO {

    @ExcelProperty(value = "员工编号", index = 0)
    @Schema(description = "员工编号", example = "1024")
    private Long employeeId;

    @ExcelProperty(value = "员工姓名", index = 1)
    @Schema(description = "员工姓名", example = "芋道")
    private String employeeName;

    @ExcelProperty(value = "工号", index = 2)
    @Schema(description = "工号", example = "HRM001")
    private String jobNumber;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;

    @ExcelProperty(value = "部门", index = 3)
    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "职位名称", example = "Java 工程师")
    @ExcelProperty(value = "岗位", index = 4)
    private String postName;

    @Schema(description = "考勤组名称", example = "总部考勤组")
    private String attendanceGroupName;

    @Schema(description = "入职时间")
    private LocalDateTime entryTime;

    @Schema(description = "员工状态", example = "1")
    private Integer employeeStatus;

    @Schema(description = "工作城市", example = "上海")
    private String workCity;

    @ExcelProperty(value = "年份", index = 5)
    @Schema(description = "年份", example = "2026")
    private Integer year;

    @ExcelProperty(value = "月份", index = 6)
    @Schema(description = "月份", example = "7")
    private Integer month;

    @ExcelProperty(value = "应出勤天数", index = 7)
    @Schema(description = "应出勤天数", example = "22")
    private Integer attendDays;

    @ExcelProperty(value = "实际出勤天数", index = 8)
    @Schema(description = "实际出勤天数", example = "21")
    private BigDecimal actualDays;

    @ExcelProperty(value = "迟到时长（分钟）", index = 9)
    @Schema(description = "迟到时长（分钟）", example = "30")
    private Integer lateMinute;

    @ExcelProperty(value = "迟到次数", index = 10)
    @Schema(description = "迟到次数", example = "2")
    private Integer lateCount;

    @ExcelProperty(value = "早退时长（分钟）", index = 11)
    @Schema(description = "早退时长（分钟）", example = "10")
    private Integer earlyMinute;

    @ExcelProperty(value = "早退次数", index = 12)
    @Schema(description = "早退次数", example = "1")
    private Integer earlyCount;

    @ExcelProperty(value = "缺卡次数", index = 13)
    @Schema(description = "缺卡次数", example = "1")
    private Integer misscardCount;

    @ExcelProperty(value = "旷工天数", index = 14)
    @Schema(description = "旷工天数", example = "0.5")
    private BigDecimal absenteeismDays;

    @ExcelProperty(value = "旷工时长（分钟）", index = 15)
    @Schema(description = "旷工时长（分钟）", example = "240")
    private Integer absenteeismMinutes;

    @ExcelProperty(value = "请假天数", index = 16)
    @Schema(description = "请假天数", example = "1")
    private BigDecimal leaveDays;

    @ExcelProperty(value = "请假时长（分钟）", index = 17)
    @Schema(description = "请假时长（分钟）", example = "480")
    private Integer leaveMinutes;

    @ExcelProperty(value = "迟到扣款", index = 18)
    @Schema(description = "迟到扣款", example = "50.00")
    private BigDecimal lateDeductAmount;

    @ExcelProperty(value = "早退扣款", index = 19)
    @Schema(description = "早退扣款", example = "50.00")
    private BigDecimal earlyDeductAmount;

    @ExcelProperty(value = "缺卡扣款", index = 20)
    @Schema(description = "缺卡扣款", example = "50.00")
    private BigDecimal misscardDeductAmount;

    @ExcelProperty(value = "旷工扣款", index = 21)
    @Schema(description = "旷工扣款", example = "100.00")
    private BigDecimal absenteeismDeductAmount;

    @ExcelProperty(value = "考勤扣款合计", index = 22)
    @Schema(description = "考勤扣款合计", example = "250.00")
    private BigDecimal attendanceDeductAmount;

    @Schema(description = "是否全勤", example = "true")
    private Boolean fullAttendance;

}
