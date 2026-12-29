package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 作业 Response VO")
@Data
public class LmsHomeworkRespVO {

    @Schema(description = "作业记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long lessonId;

    @Schema(description = "课时名称", example = "课后作业")
    private String lessonName;

    @Schema(description = "提交轮次", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer attemptIndex;

    @Schema(description = "是否最新一轮", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean latest;

    @Schema(description = "提交时的作业要求", example = "<p>作业要求</p>")
    private String question;

    @Schema(description = "学员提交正文", example = "我的答案")
    private String content;

    @Schema(description = "提交附件")
    private List<LmsFileRespVO> attachments;

    @Schema(description = "提交时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime submitTime;

    @Schema(description = "作业状态，参见 LmsHomeworkStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "得分", example = "90")
    private Integer score;

    @Schema(description = "批改评语", example = "完成得很好")
    private String comment;

    @Schema(description = "批改人用户编号", example = "1")
    private Long graderUserId;

    @Schema(description = "批改人昵称", example = "李四")
    private String graderNickname;

    @Schema(description = "批改时间")
    private LocalDateTime gradeTime;

}
