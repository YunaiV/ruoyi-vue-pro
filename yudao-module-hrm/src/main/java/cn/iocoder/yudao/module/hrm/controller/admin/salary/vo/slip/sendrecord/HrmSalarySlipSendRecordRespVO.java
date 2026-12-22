package cn.iocoder.yudao.module.hrm.controller.admin.salary.vo.slip.sendrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - HRM 工资条发放记录 Response VO")
@Data
public class HrmSalarySlipSendRecordRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "工资表编号", example = "1024")
    private Long monthRecordId;

    @Schema(description = "计薪人数", example = "10")
    private Integer employeeCount;

    @Schema(description = "发薪人数", example = "10")
    private Integer sendEmployeeCount;

    @Schema(description = "已读人数", example = "10")
    private Integer readCount;

    @Schema(description = "年份", example = "2026")
    private Integer year;

    @Schema(description = "月份", example = "7")
    private Integer month;

    @Schema(description = "创建人编号", example = "1")
    private String creator;

    @Schema(description = "创建人姓名", example = "芋道")
    private String creatorName;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
