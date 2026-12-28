package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.certificate.LmsCertificateStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - LMS 证书分页 Request VO")
@Data
public class LmsCertificatePageReqVO extends PageParam {

    @Schema(description = "持证人姓名，模糊匹配", example = "张")
    private String userName;

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "计划编号", example = "1024")
    private Long planId;

    @Schema(description = "证书状态，参见 LmsCertificateStatusEnum 枚举，临期表示 30 天内到期", example = "1")
    @InEnum(value = LmsCertificateStatusEnum.class, message = "证书状态必须是 {value}")
    private Integer status;

    @Schema(description = "发证时间", example = "[2026-01-01 00:00:00, 2026-01-31 23:59:59]")
    @Size(min = 2, max = 2, message = "发证时间范围格式不正确")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] issueTime;

}
