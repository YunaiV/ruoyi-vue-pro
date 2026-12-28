package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 课程答疑 Response VO")
@Data
public class LmsCourseQaRespVO {

    @Schema(description = "答疑编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "课时编号", example = "0")
    private Long lessonId;

    @Schema(description = "课时名称", example = "第一课")
    private String lessonName;

    @Schema(description = "所属提问编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long parentId;

    @Schema(description = "发布人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "发布人昵称", example = "张三")
    private String nickname;

    @Schema(description = "内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "这里如何理解？")
    private String content;

    @Schema(description = "图片地址列表", example = "[\"https://www.iocoder.cn/a.png\"]")
    private List<String> picUrls;

    @Schema(description = "是否教学方回复", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean lecturerReply;

    @Schema(description = "是否已答复", example = "false")
    private Boolean replied;

    @Schema(description = "未隐藏回复数", example = "1")
    private Integer replyCount;

    @Schema(description = "最近提问或追问时间")
    private LocalDateTime lastAskTime;

    @Schema(description = "是否置顶", example = "false")
    private Boolean top;

    @Schema(description = "是否隐藏", example = "false")
    private Boolean hidden;

    @Schema(description = "隐藏原因", example = "内容违规")
    private String hideReason;

    @Schema(description = "发布时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "回复列表，按发布时间升序")
    private List<LmsCourseQaRespVO> replies;

}
