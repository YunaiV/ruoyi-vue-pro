package cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课程章节新增/修改 Request VO")
@Data
public class LmsCourseChapterSaveReqVO {

    @Schema(description = "章节编号", example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

    @Schema(description = "章节名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一章")
    @NotBlank(message = "章节名称不能为空")
    @Size(max = 128, message = "章节名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "章节说明", example = "基础知识")
    @Size(max = 512, message = "章节说明长度不能超过 512 个字符")
    private String description;

}
