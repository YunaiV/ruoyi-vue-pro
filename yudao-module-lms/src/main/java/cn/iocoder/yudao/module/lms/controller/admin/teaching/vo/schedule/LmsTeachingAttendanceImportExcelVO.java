package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;

/**
 * LMS 直播参会导入 Excel VO
 */
@Data
public class LmsTeachingAttendanceImportExcelVO {

    @ExcelProperty("手机号")
    private String mobile;

    @ExcelProperty("用户账号")
    private String username;

    @ExcelProperty("参会时间")
    private LocalDateTime signInTime;

    @ExcelProperty("参会时长（分钟）")
    private Integer durationMinutes;

}
