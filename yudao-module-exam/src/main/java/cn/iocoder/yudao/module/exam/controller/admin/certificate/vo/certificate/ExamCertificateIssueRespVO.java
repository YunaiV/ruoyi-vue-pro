package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 手动颁发证书 Response VO")
@Data
public class ExamCertificateIssueRespVO {

    @Schema(description = "颁发数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer successCount = 0;

    @Schema(description = "已持证而跳过的数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer skipCount = 0;

    @Schema(description = "失败原因列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> failures = new ArrayList<>();

}
