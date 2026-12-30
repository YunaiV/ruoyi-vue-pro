package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习中心课程附件下载记录 Request VO")
@Data
public class LmsPortalAttachmentDownloadReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "附件地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/handbook.pdf")
    @NotBlank(message = "附件地址不能为空")
    @Size(max = 1024, message = "附件地址长度不能超过 1024 个字符")
    private String url;

}
