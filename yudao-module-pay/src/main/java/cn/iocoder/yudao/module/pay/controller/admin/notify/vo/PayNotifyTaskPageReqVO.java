package cn.iocoder.yudao.module.pay.controller.admin.notify.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.pay.enums.notify.PayNotifyStatusEnum;
import cn.iocoder.yudao.module.pay.enums.notify.PayNotifyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 回调通知分页 Request VO")
@Data
public class PayNotifyTaskPageReqVO extends PageParam {

    @Schema(description = "应用编号", example = "10636")
    private Long appId;

    @Schema(description = "通知类型，参见 PayNotifyTypeEnum 枚举", example = "2")
    @InEnum(PayNotifyTypeEnum.class)
    private Integer type;

    @Schema(description = "数据编号", example = "6722")
    private Long dataId;

    @Schema(description = "通知状态，参见 PayNotifyStatusEnum 枚举", example = "10")
    @InEnum(PayNotifyStatusEnum.class)
    private Integer status;

    @Schema(description = "商户订单编号", example = "26697")
    private String merchantOrderId;

    @Schema(description = "商户退款编号", example = "26697")
    private String merchantRefundId;

    @Schema(description = "商户转账编号", example = "26697")
    private String merchantTransferId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
