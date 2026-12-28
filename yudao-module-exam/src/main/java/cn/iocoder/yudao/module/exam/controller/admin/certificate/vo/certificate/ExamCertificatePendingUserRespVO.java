package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 已及格、未持证的考生 Response VO")
@Data
public class ExamCertificatePendingUserRespVO {

    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道")
    private String nickname;

    @Schema(description = "部门名称", example = "生产制造部")
    private String deptName;

    @Schema(description = "成绩", requiredMode = Schema.RequiredMode.REQUIRED, example = "89")
    private BigDecimal finalScore;

}
