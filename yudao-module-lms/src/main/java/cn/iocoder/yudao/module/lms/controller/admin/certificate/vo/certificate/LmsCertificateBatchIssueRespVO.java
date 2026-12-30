package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 批量颁发计划结业证书 Response VO")
@Data
public class LmsCertificateBatchIssueRespVO {

    @Schema(description = "符合条件的结业学员总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer totalCount;

    @Schema(description = "本次新颁发成功数", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Integer successCount;

    @Schema(description = "已颁发自动跳过数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer skipCount;

    @Schema(description = "颁发失败数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer failureCount;

    @Schema(description = "失败明细列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"张三：证书已颁发\"]")
    private List<String> failureReasons;

}
