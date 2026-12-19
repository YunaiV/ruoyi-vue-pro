package cn.iocoder.yudao.module.mp.controller.admin.account.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 公众号账号 Response VO")
@Data
public class MpAccountRespVO {

    @Schema(description = "公众号名称", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "芋道源码")
    private String name;

    @Schema(description = "公众号微信号", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "yudaoyuanma")
    private String account;

    @Schema(description = "公众号 appId", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "wx5b23ba7a5589ecbb")
    private String appId;

    @Schema(description = "公众号密钥", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "3a7b3b20c537e52e74afd395eb85f61f")
    private String appSecret;

    @Schema(description = "公众号 token", requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, example = "kangdayuzhen")
    private String token;

    @Schema(description = "加密密钥", example = "gjN+Ksei")
    private String aesKey;

    @Schema(description = "备注", example = "请关注芋道源码，学习技术")
    private String remark;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "二维码图片 URL", example = "https://www.iocoder.cn/1024.png")
    private String qrCodeUrl;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
