package cn.iocoder.yudao.module.lms.controller.admin.course.vo.file;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - LMS 附件 Response VO")
@Data
public class LmsFileRespVO {

    @Schema(description = "文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "资料.pdf")
    private String name;

    @Schema(description = "文件大小，单位：字节", example = "102400")
    private Long fileSize;

    @Schema(description = "文件扩展名", example = "pdf")
    private String extension;

    @Schema(description = "文件访问地址，编辑回显返回原始地址，学习与批改返回短期访问地址", example = "https://www.iocoder.cn/a.pdf")
    private String url;

}
