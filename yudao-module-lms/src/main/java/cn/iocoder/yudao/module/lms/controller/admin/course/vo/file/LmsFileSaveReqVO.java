package cn.iocoder.yudao.module.lms.controller.admin.course.vo.file;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.URL;

@Schema(description = "管理后台 - LMS 附件保存 Request VO")
@Data
public class LmsFileSaveReqVO {

    @Schema(description = "文件访问地址，由文件上传接口返回", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/a.pdf")
    @NotBlank(message = "文件访问地址不能为空")
    @Size(max = 1024, message = "文件访问地址长度不能超过 1024 个字符")
    @URL(message = "文件访问地址格式不正确")
    private String url;

    @Schema(description = "文件名", example = "资料.pdf")
    @Size(max = 256, message = "文件名长度不能超过 256 个字符")
    private String name;

    @Schema(description = "文件扩展名", example = "pdf")
    @Size(max = 32, message = "文件扩展名长度不能超过 32 个字符")
    private String extension;

    @Schema(description = "文件大小，单位：字节", example = "102400")
    @Min(value = 0, message = "文件大小不能小于 0")
    private Long fileSize;

}
