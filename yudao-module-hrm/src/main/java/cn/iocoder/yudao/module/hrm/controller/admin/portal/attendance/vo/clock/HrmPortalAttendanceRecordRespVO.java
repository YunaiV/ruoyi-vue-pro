package cn.iocoder.yudao.module.hrm.controller.admin.portal.attendance.vo.clock;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - HRM 员工端考勤记录 Response VO")
@Data
public class HrmPortalAttendanceRecordRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "员工编号", example = "1024")
    private Long employeeId;

    @Schema(description = "打卡时间")
    private LocalDateTime clockTime;

    @Schema(description = "员工端考勤记录类型", example = "1")
    private Integer type;

    @Schema(description = "应打卡时间")
    private LocalDateTime attendanceTime;

    @Schema(description = "来源类型", example = "1")
    private Integer sourceType;

    @Schema(description = "员工端考勤记录状态", example = "0")
    private Integer status;

    @Schema(description = "阶段", example = "1")
    private Integer stage;

    @Schema(description = "地址", example = "上海市浦东新区")
    private String address;

    @Schema(description = "经度", example = "121.473701")
    private BigDecimal longitude;

    @Schema(description = "纬度", example = "31.230416")
    private BigDecimal latitude;

    @Schema(description = "WiFi 名称", example = "office_wifi")
    private String ssid;

    @Schema(description = "WiFi MAC 地址", example = "00:11:22:33:44:55")
    private String mac;

    @Schema(description = "备注", example = "核心业绩指标")
    private String remark;

}
