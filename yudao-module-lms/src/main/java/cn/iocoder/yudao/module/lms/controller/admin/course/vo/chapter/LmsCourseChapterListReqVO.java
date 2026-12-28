package cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课程章节列表 Request VO")
@Data
public class LmsCourseChapterListReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

}
