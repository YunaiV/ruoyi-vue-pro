package cn.iocoder.yudao.module.member.controller.app.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

<<<<<<< HEAD
import javax.validation.constraints.NotEmpty;

@Schema(description = "用户 APP - 基于微信小程序的授权码，修改手机 Request VO")
=======
@Schema(description = "用户 App - 基于微信小程序的授权码，更新手机 Request VO")
>>>>>>> 824c9af374a2ea6042378fb0ef7af9c51d275937
@Data
public class AppMemberUserUpdateMobileByWeixinReqVO {

    @Schema(description = "手机 code，小程序通过 wx.getPhoneNumber 方法获得",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "hello")
    @NotEmpty(message = "手机 code 不能为空")
    private String code;

}
