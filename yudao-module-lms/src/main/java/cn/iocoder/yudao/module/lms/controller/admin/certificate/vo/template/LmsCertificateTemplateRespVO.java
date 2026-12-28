package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 证书模板 Response VO")
@Data
public class LmsCertificateTemplateRespVO {

    @Schema(description = "模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "培训结业模板")
    private String name;

    @Schema(description = "证书主标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "结业证书")
    private String title;

    @Schema(description = "正文文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "{userName} 已完成 {courseName}")
    private String content;

    @Schema(description = "颁发机构名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道科技")
    private String issuerName;

    @Schema(description = "底图地址", example = "https://www.iocoder.cn/a.png")
    private String backgroundUrl;

    @Schema(description = "Logo 地址", example = "https://www.iocoder.cn/a.png")
    private String logoUrl;

    @Schema(description = "公章地址", example = "https://www.iocoder.cn/a.png")
    private String sealUrl;

    @Schema(description = "签名地址", example = "https://www.iocoder.cn/a.png")
    private String signatureUrl;

    @Schema(description = "签发人姓名及职务", example = "张三 培训总监")
    private String signerName;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
