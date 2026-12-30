package cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 课时观看记录分页 Request VO")
@Data
public class LmsLessonRecordPageReqVO extends PageParam {

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "课时编号", example = "2048")
    private Long lessonId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "是否完成", example = "true")
    private Boolean finished;

    @Schema(description = "完成时间")
    @Size(min = 2, max = 2, message = "完成时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] finishTime;

}
