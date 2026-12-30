package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - LMS 课时学习初始化 Response VO")
@Data
public class LmsPortalLearnRespVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long enrollmentId;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
    private String courseName;

    @Schema(description = "计划编号，0 表示自主选课，-1 表示学员视角试学", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long planId;

    @Schema(description = "是否为学员视角试学", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean preview;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    private BigDecimal progress;

    @Schema(description = "是否允许拖动进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowDrag;

    @Schema(description = "是否允许倍速播放", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowSpeed;

    @Schema(description = "最近学习课时编号", example = "1024")
    private Long lastLessonId;

    @Schema(description = "课程附件")
    private List<LmsFileRespVO> attachments;

    @Schema(description = "课程大纲", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Chapter> chapters;

    @Schema(description = "章节")
    @Data
    public static class Chapter {

        @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "章节名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一章")
        private String name;

        @Schema(description = "课时列表", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Lesson> lessons;

    }

    @Schema(description = "课时")
    @Data
    public static class Lesson {

        @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
        private String name;

        @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "音视频时长，单位：秒", example = "600")
        private Integer duration;

        @Schema(description = "学习进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.00")
        private BigDecimal progress;

        @Schema(description = "是否完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean finished;

        @Schema(description = "是否未解锁", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean locked;

    }

}
