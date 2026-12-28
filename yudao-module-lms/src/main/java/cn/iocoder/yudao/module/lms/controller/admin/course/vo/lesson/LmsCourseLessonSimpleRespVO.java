package cn.iocoder.yudao.module.lms.controller.admin.course.vo.lesson;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

// TODO @AI：simple 能不能去掉，非必要的情况下，非必要 agents md；
@Schema(description = "管理后台 - LMS 课时精简 Response VO")
@Data
public class LmsCourseLessonSimpleRespVO {

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "章节编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long chapterId;

    @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
    private String name;

    @Schema(description = "课时类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "音视频时长，单位：秒", example = "600")
    private Integer duration;

    @Schema(description = "章内显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

}
