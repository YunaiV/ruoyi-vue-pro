package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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

    @Schema(description = "有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "3600")
    private Integer effectiveDuration;

    @Schema(description = "完成课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer finishedLessonCount;

    @Schema(description = "课时总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer lessonCount;

    @Schema(description = "完课奖励学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
    private BigDecimal credit;

    @Schema(description = "是否已颁发课程证书，不含已撤销", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean hasCertificate;

    @Schema(description = "是否需要完课合规承诺", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean requireAcknowledgement;

    @Schema(description = "合规承诺文案，空时使用默认承诺文案", example = "本人已认真学习全部内容，并承诺遵守相关规定")
    private String acknowledgementText;

    @Schema(description = "合规承诺确认时间")
    private LocalDateTime acknowledgeTime;

    @Schema(description = "是否需要讲师当面签字核验", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean requireSignOff;

    @Schema(description = "讲师签字核验人昵称", example = "李四")
    private String signOffUserNickname;

    @Schema(description = "讲师签字核验时间")
    private LocalDateTime signOffTime;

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
