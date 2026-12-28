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

    @Schema(description = "课时类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "文件地址或外链地址", example = "https://www.iocoder.cn/a.mp4")
    private String url;

    @Schema(description = "字幕地址", example = "https://www.iocoder.cn/a.vtt")
    private String subtitleUrl;

    @Schema(description = "图文正文或作业要求", example = "<p>正文</p>")
    private String content;

    @Schema(description = "音视频时长，单位：秒", example = "600")
    private Integer duration;

    @Schema(description = "讲师备注", example = "重点讲解")
    private String instructorNotes;

    @Schema(description = "章内显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

}
