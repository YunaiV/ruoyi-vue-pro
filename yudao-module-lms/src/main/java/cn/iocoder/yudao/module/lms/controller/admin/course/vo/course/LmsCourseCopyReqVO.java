package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课程复制 Request VO")
@Data
public class LmsCourseCopyReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long id;

    @Schema(description = "新课程名称，为空时使用原名称加副本后缀", example = "信息安全必修课（副本）")
    @Size(max = 128, message = "新课程名称长度不能超过 128 个字符")
    private String name;

}
