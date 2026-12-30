package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心笔记列表 Request VO")
@Data
public class LmsPortalNoteListReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

    @Schema(description = "课时编号；为空表示课程下全部课时", example = "2048")
    private Long lessonId;

}
