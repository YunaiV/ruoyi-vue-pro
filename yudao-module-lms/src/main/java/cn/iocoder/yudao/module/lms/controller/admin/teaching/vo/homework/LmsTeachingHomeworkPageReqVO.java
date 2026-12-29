package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 作业批改分页 Request VO")
@Data
public class LmsTeachingHomeworkPageReqVO extends PageParam {

    @Schema(description = "是否查看全部，需要对应权限", example = "false")
    private Boolean queryAll;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "作业状态，参见 LmsHomeworkStatusEnum 枚举", example = "10")
    @InEnum(value = LmsHomeworkStatusEnum.class, message = "作业状态必须是 {value}")
    private Integer status;

    @Schema(description = "是否最新一轮，默认为 true", example = "true")
    private Boolean latest = true;

    @Schema(description = "提交时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "提交时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] submitTime;

}
