package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心修改笔记 Request VO")
@Data
public class LmsPortalNoteUpdateReqVO {

    @Schema(description = "笔记编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "笔记编号不能为空")
    private Long id;

    @Schema(description = "笔记内容；与划词摘录不能同时为空", example = "这里是重点")
    @Size(max = 2000, message = "笔记内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "高亮颜色：yellow、green、blue、pink、purple；为空表示不修改", example = "green")
    @Size(max = 16, message = "高亮颜色长度不能超过 16 个字符")
    private String color;

}
