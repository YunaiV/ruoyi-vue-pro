package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 证书模板 Response VO")
@Data
public class ExamCertificateTemplateRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全结业证")
    private String name;

    @Schema(description = "发证机构", example = "芋道科技")
    private String organizationName;

    @Schema(description = "底图标识，参见 ExamCertificateBackgroundEnum 枚举", example = "background-1")
    private String backgroundKey;

    @Schema(description = "视觉印章地址", example = "https://www.iocoder.cn/seal.png")
    private String sealUrl;

    @Schema(description = "证书编号前缀", example = "SAFE")
    private String noPrefix;

    @Schema(description = "有效天数；0 表示永久有效", example = "365")
    private Integer validDays;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "用于安全考核")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
