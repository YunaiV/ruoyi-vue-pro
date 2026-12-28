package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 课程大纲排序 Request VO")
@Data
public class LmsCourseOutlineSortReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

    @Schema(description = "章节列表，按显示顺序排列", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "章节列表不能为空")
    @Valid
    private List<Chapter> chapters;

    @Schema(description = "章节")
    @Data
    public static class Chapter {

        @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "章节编号不能为空")
        private Long id;

        @Schema(description = "课时编号列表，按显示顺序排列", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2]")
        @NotEmpty(message = "课时编号列表不能为空")
        private List<Long> lessonIds;

    }

}
