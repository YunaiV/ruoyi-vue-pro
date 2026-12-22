package cn.iocoder.yudao.module.pay.controller.admin.channel.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.pay.enums.PayChannelEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Schema(description = "管理后台 - 支付渠道 创建 Request VO")
@Data
public class PayChannelCreateReqVO {

    @Schema(description = "开启状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "开启状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "备注", example = "我是小备注")
    private String remark;

    @Schema(description = "渠道费率，单位：百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "渠道费率，单位：百分比不能为空")
    private Double feeRate;

    @Schema(description = "应用编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "应用编号不能为空")
    private Long appId;

    @Schema(description = "渠道编码，参见 PayChannelEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "alipay_pc")
    @NotNull(message = "渠道编码不能为空")
    @InEnum(PayChannelEnum.class)
    private String code;

    @Schema(description = "渠道配置的 json 字符串", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"serverUrl\":\"https://openapi-sandbox.dl.alipaydev.com/gateway.do\",\"appId\":\"2021000000000000\",\"signType\":\"RSA2\",\"mode\":1,\"privateKey\":\"EXAMPLE_PRIVATE_KEY\",\"alipayPublicKey\":\"EXAMPLE_ALIPAY_PUBLIC_KEY\"}")
    @NotBlank(message = "渠道配置不能为空")
    private String config;

}
