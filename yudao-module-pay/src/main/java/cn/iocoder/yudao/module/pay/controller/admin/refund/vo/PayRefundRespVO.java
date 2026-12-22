package cn.iocoder.yudao.module.pay.controller.admin.refund.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 退款订单 Response VO")
@Data
public class PayRefundRespVO {

    @Schema(description = "支付退款编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "外部退款号", requiredMode = Schema.RequiredMode.REQUIRED, example = "110")
    private String no;

    @Schema(description = "应用编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long appId;

    @Schema(description = "应用名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "我是芋艿")
    private String appName;

    @Schema(description = "渠道编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long channelId;

    @Schema(description = "渠道编码，参见 PayChannelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "wx_app")
    private String channelCode;

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long orderId;

    // ========== 商户相关字段 ==========

    @Schema(description = "商户订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "225")
    private String merchantOrderId;

    @Schema(description = "商户退款订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "512")
    private String merchantRefundId;

    @Schema(description = "异步通知地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "http://127.0.0.1:48080/pay/notify")
    private String notifyUrl;

    // ========== 退款相关字段 ==========

    @Schema(description = "退款状态，参见 PayRefundStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "支付金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long payPrice;

    @Schema(description = "退款金额,单位分", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long refundPrice;

    @Schema(description = "退款原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "我要退了")
    private String reason;

    @Schema(description = "用户 IP", requiredMode = Schema.RequiredMode.REQUIRED, example = "127.0.0.1")
    private String userIp;

    // ========== 渠道相关字段 ==========

    @Schema(description = "渠道订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "233")
    private String channelOrderNo;

    @Schema(description = "渠道退款单号", example = "2022")
    private String channelRefundNo;

    @Schema(description = "退款成功时间")
    private LocalDateTime successTime;

    @Schema(description = "调用渠道的错误码", example = "ACQ.TRADE_NOT_EXIST")
    private String channelErrorCode;

    @Schema(description = "调用渠道的错误提示", example = "交易不存在")
    private String channelErrorMsg;

    @Schema(description = "支付渠道的同步/异步通知的内容", example = "{\"status\":10,\"outRefundNo\":\"110\",\"channelRefundNo\":\"2022\"}")
    private String channelNotifyData;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
