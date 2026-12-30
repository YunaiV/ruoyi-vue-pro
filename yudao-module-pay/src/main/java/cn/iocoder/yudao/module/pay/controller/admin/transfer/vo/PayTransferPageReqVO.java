package cn.iocoder.yudao.module.pay.controller.admin.transfer.vo;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.pay.enums.transfer.PayTransferStatusEnum;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 转账单分页 Request VO")
@Data
public class PayTransferPageReqVO extends PageParam {

    @Schema(description = "转账单号", example = "2014888")
    private String no;

    @Schema(description = "应用编号", example = "12831")
    private Long appId;

    @Schema(description = "渠道编码，参见 PayChannelEnum 枚举", example = "wx_app")
    private String channelCode;

    @Schema(description = "商户转账单编号", example = "17481")
    private String merchantOrderId;

    @Schema(description = "转账状态，参见 PayTransferStatusEnum 枚举", example = "10")
    @InEnum(PayTransferStatusEnum.class)
    private Integer status;

    @Schema(description = "收款人姓名", example = "王五")
    private String userName;

    @Schema(description = "收款人账号", example = "26589")
    private String userAccount;

    @Schema(description = "渠道转账单号", example = "2048")
    private String channelTransferNo;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

}
