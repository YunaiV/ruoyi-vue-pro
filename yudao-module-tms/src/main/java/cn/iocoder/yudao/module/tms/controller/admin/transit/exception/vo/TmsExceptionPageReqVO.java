package cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionLiableTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 异常理赔分页 Request VO")
@Data
public class TmsExceptionPageReqVO extends PageParam {

    @Schema(description = "异常单号", example = "NO202612240001")
    private String no;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "派车单号", example = "TR202612240001")
    private String tripNo;

    @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举", example = "10")
    @InEnum(TmsExceptionTypeEnum.class)
    private Integer type;

    @Schema(description = "状态，参见 TmsExceptionStatusEnum 枚举", example = "0")
    @InEnum(TmsExceptionStatusEnum.class)
    private Integer status;

    @Schema(description = "责任方类型，参见 TmsExceptionLiableTypeEnum 枚举", example = "10")
    @InEnum(TmsExceptionLiableTypeEnum.class)
    private Integer liableType;

    @Schema(description = "上报来源，参见 TmsExceptionReportSourceEnum 枚举", example = "10")
    @InEnum(TmsExceptionReportSourceEnum.class)
    private Integer reportSource;

    @Schema(description = "发生时间")
    @Size(min = 2, max = 2, message = "发生时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] occurTime;

}
