package cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课时 Response VO")
@Data
public class LmsCourseLessonRespVO {

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long chapterId;

    @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
    private String name;

    @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "文件地址或外链地址", example = "https://www.iocoder.cn/a.mp4")
    private String url;

    @Schema(description = "图文正文或作业要求", example = "<p>正文</p>")
    private String content;

    @Schema(description = "音视频时长或非视频最低停留时长，单位：秒；0 表示不限制停留", example = "600")
    private Integer duration;

    @Schema(description = "讲师备注", example = "重点讲解")
    private String instructorNotes;

    @Schema(description = "是否发布：false 草稿，仅管理端可见；true 已发布，学员可见", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean published;

    @Schema(description = "是否允许未选课试看", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean preview;

    @Schema(description = "作业是否提交即完课：false 批改通过完课；true 提交即完课", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean completeOnSubmit;

    @Schema(description = "章内显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

}
