package cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson.LmsCourseLessonRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 课程章节 Response VO")
@Data
public class LmsCourseChapterRespVO {

    @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "章节名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一章")
    private String name;

    @Schema(description = "章节说明", example = "基础知识")
    private String description;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "课时列表，不包含课时内容与讲师备注", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LmsCourseLessonRespVO> lessons;

}
