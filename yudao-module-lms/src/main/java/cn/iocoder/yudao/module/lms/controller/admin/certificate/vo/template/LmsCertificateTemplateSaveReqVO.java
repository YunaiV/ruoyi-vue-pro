package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 证书模板保存 Request VO")
@Data
public class LmsCertificateTemplateSaveReqVO {

    @Schema(description = "模板编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "培训结业模板")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 64, message = "模板名称长度不能超过 64 个字符")
    private String name;

    @Schema(description = "证书主标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "结业证书")
    @NotBlank(message = "证书主标题不能为空")
    @Size(max = 30, message = "证书主标题长度不能超过 30 个字符")
    private String title;

    @Schema(description = "正文文案，支持 {userName}、{courseName}、{issueDate} 占位符", requiredMode = Schema.RequiredMode.REQUIRED, example = "{userName} 已完成 {courseName}")
    @NotBlank(message = "正文文案不能为空")
    @Size(max = 500, message = "正文文案长度不能超过 500 个字符")
    private String content;

    @Schema(description = "颁发机构名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道科技")
    @NotBlank(message = "颁发机构名称不能为空")
    @Size(max = 50, message = "颁发机构名称长度不能超过 50 个字符")
    private String issuerName;

    @Schema(description = "底图地址，为空时使用默认版式", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "底图地址长度不能超过 512 个字符")
    private String backgroundUrl;

    @Schema(description = "Logo 地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "Logo 地址长度不能超过 512 个字符")
    private String logoUrl;

    @Schema(description = "公章地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "公章地址长度不能超过 512 个字符")
    private String sealUrl;

    @Schema(description = "签名地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "签名地址长度不能超过 512 个字符")
    private String signatureUrl;

    @Schema(description = "签发人姓名及职务", example = "张三 培训总监")
    @Size(max = 30, message = "签发人姓名及职务长度不能超过 30 个字符")
    private String signerName;

}
