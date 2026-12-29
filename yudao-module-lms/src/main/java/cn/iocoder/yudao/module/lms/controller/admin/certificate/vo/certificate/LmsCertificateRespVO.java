package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 证书 Response VO")
@Data
public class LmsCertificateRespVO {

    @Schema(description = "证书编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "来源类型，参见 LmsCertificateSourceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sourceType;

    @Schema(description = "来源编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long sourceId;

    @Schema(description = "持证用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "持证人姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张三")
    private String userName;

    @Schema(description = "发证时部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "课程标题", example = "信息安全必修课")
    private String courseTitle;

    @Schema(description = "计划编号", example = "1024")
    private Long planId;

    @Schema(description = "计划标题", example = "新员工入职培训")
    private String planTitle;

    @Schema(description = "发证时的模板内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private TemplateSnapshot templateSnapshot;

    @Schema(description = "验真码", requiredMode = Schema.RequiredMode.REQUIRED, example = "A1B2C3D4")
    private String verifyCode;

    @Schema(description = "发证时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime issueTime;

    @Schema(description = "到期时间，为空表示永久有效")
    private LocalDateTime expireTime;

    @Schema(description = "是否已撤销", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean revoked;

    @Schema(description = "撤销时间")
    private LocalDateTime revokeTime;

    @Schema(description = "撤销原因", example = "信息有误")
    private String revokeReason;

    @Schema(description = "证书状态，参见 LmsCertificateStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "发证时的模板内容")
    @Data
    public static class TemplateSnapshot {

        @Schema(description = "证书主标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "培训结业证书")
        private String title;

        @Schema(description = "正文文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "{userName} 已完成“{courseName}”的全部学习内容")
        private String content;

        @Schema(description = "颁发机构名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "企业培训中心")
        private String issuerName;

        @Schema(description = "底图地址", example = "https://www.iocoder.cn/background.png")
        private String backgroundUrl;

        @Schema(description = "Logo 地址", example = "https://www.iocoder.cn/logo.png")
        private String logoUrl;

        @Schema(description = "公章地址", example = "https://www.iocoder.cn/seal.png")
        private String sealUrl;

        @Schema(description = "签名地址", example = "https://www.iocoder.cn/signature.png")
        private String signatureUrl;

        @Schema(description = "签发人姓名及职务", example = "张三 培训总监")
        private String signerName;

    }

}
