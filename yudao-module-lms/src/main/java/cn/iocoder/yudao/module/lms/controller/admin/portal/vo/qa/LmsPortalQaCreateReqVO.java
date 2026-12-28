package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

import java.util.List;

@Schema(description = "管理后台 - LMS 学员提问 Request VO")
@Data
public class LmsPortalQaCreateReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号，0 表示课程级提问", example = "0")
    private Long lessonId;

    @Schema(description = "追问的提问编号，0 表示新提问", example = "0")
    private Long parentId;

    @Schema(description = "内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "这里如何理解？")
    @NotBlank(message = "内容不能为空")
    @Size(max = 2000, message = "内容长度不能超过 2000 个字符")
    private String content;

    @Schema(description = "图片地址列表", example = "[\"https://www.iocoder.cn/a.png\"]")
    @Size(max = 9, message = "图片地址列表数量不能超过 9 个")
    private List<@NotBlank(message = "图片地址不能为空") @URL(message = "图片地址格式不正确") String> picUrls;

}
