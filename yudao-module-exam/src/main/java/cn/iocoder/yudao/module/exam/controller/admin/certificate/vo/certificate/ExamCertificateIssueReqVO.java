package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 手动颁发证书 Request VO")
@Data
public class ExamCertificateIssueReqVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "用户编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "1,2")
    @NotEmpty(message = "用户不能为空")
    @Size(max = 500, message = "单次最多颁发 500 张证书")
    private List<Long> userIds;

}
