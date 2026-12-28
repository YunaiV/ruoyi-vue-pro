package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 课程分页 Request VO")
@Data
public class LmsCoursePageReqVO extends PageParam {

    @Schema(description = "课程名称，模糊匹配", example = "安全")
    private String name;

    @Schema(description = "分类编号，包含子分类", example = "1024")
    private Long categoryId;

    @Schema(description = "课程状态，参见 LmsCourseStatusEnum 枚举", example = "1")
    @InEnum(value = LmsCourseStatusEnum.class, message = "课程状态必须是 {value}")
    private Integer status;

    @Schema(description = "讲师编号", example = "1024")
    private Long lecturerId;

    @Schema(description = "是否禁止自主选课", example = "false")
    private Boolean disableSelfLearning;

    @Schema(description = "创建时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
