package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 选课分页 Request VO")
@Data
public class LmsEnrollmentPageReqVO extends PageParam {

    @Schema(description = "学员用户编号", example = "1")
    private Long userId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "计划编号，0 表示自主选课", example = "0")
    private Long planId;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", example = "10")
    @InEnum(value = LmsEnrollmentStatusEnum.class, message = "选课状态必须是 {value}")
    private Integer status;

    @Schema(description = "选课时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "选课时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

    @Schema(description = "完课时间")
    @Size(min = 2, max = 2, message = "完课时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] finishTime;

}
