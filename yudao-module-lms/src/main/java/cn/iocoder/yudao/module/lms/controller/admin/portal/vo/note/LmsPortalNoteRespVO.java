package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 学习中心笔记 Response VO")
@Data
public class LmsPortalNoteRespVO {

    @Schema(description = "笔记编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long lessonId;

    @Schema(description = "课时名称", example = "第一课")
    private String lessonName;

    @Schema(description = "笔记内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "这里是重点")
    private String content;

    @Schema(description = "图文划词摘录原文；为空表示普通笔记", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产责任制")
    private String quoteText;

    @Schema(description = "高亮颜色：yellow、green、blue、pink、purple；为空表示无高亮", requiredMode = Schema.RequiredMode.REQUIRED, example = "yellow")
    private String color;

    @Schema(description = "音视频记录时间点，单位：秒；0 表示无时间点", requiredMode = Schema.RequiredMode.REQUIRED, example = "125")
    private Integer videoTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
