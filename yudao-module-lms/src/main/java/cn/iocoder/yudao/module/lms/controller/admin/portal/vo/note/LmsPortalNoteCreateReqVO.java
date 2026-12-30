package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心新增笔记 Request VO")
@Data
public class LmsPortalNoteCreateReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "课时编号不能为空")
    private Long lessonId;

    @Schema(description = "笔记内容；与划词摘录不能同时为空", example = "这里是重点")
    @Size(max = 2000, message = "笔记内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "图文划词摘录原文；为空表示普通笔记", example = "安全生产责任制")
    @Size(max = 500, message = "划词摘录长度不能超过 500 个字符")
    private String quoteText;

    @Schema(description = "高亮颜色：yellow、green、blue、pink、purple", example = "yellow")
    @Size(max = 16, message = "高亮颜色长度不能超过 16 个字符")
    private String color;

    @Schema(description = "音视频记录时间点，单位：秒；0 表示无时间点", example = "125")
    @Min(value = 0, message = "音视频记录时间点不能小于 0")
    private Integer videoTime;

}
