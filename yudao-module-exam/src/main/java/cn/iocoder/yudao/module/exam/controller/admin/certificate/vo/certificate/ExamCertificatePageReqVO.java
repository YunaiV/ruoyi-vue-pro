package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 证书分页 Request VO")
@Data
public class ExamCertificatePageReqVO extends PageParam {

    @Schema(description = "证书编号", example = "SAFE20261224000001")
    private String certificateNo;

    @Schema(description = "持证人姓名", example = "芋道")
    private String userName;

    @Schema(description = "部门编号，包含下级部门", example = "100")
    private Long deptId;

    @Schema(description = "考试编号", example = "1024")
    private Long examinationId;

    @Schema(description = "状态，参见 ExamCertificateStatusEnum 枚举", example = "1")
    @InEnum(ExamCertificateStatusEnum.class)
    private Integer status;

    @Schema(description = "颁发时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "颁发时间必须包含开始与结束时间")
    private LocalDateTime[] issueTime;

    @Schema(description = "到期时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "到期时间必须包含开始与结束时间")
    private LocalDateTime[] expireTime;

}
