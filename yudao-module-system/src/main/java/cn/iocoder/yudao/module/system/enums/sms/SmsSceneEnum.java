package cn.iocoder.yudao.module.system.enums.sms;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 用户短信验证码发送场景的枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SmsSceneEnum implements ArrayValuable<Integer> {

    MEMBER_LOGIN(1, "user-sms-login", "会员用户 - 手机号登陆", UserTypeEnum.MEMBER),
    MEMBER_UPDATE_MOBILE(2, "user-update-mobile", "会员用户 - 修改手机", UserTypeEnum.MEMBER),
    MEMBER_UPDATE_PASSWORD(3, "user-update-password", "会员用户 - 修改密码", UserTypeEnum.MEMBER),
    MEMBER_RESET_PASSWORD(4, "user-reset-password", "会员用户 - 忘记密码", UserTypeEnum.MEMBER),
    MEMBER_REGISTER(5, "user-sms-register", "会员用户 - 手机号注册", UserTypeEnum.MEMBER),

    ADMIN_MEMBER_LOGIN(21, "admin-sms-login", "后台用户 - 手机号登录", UserTypeEnum.ADMIN),
    ADMIN_MEMBER_REGISTER(22, "admin-sms-register", "后台用户 - 手机号注册", UserTypeEnum.ADMIN),
    ADMIN_MEMBER_RESET_PASSWORD(23, "admin-reset-password", "后台用户 - 忘记密码", UserTypeEnum.ADMIN),

    ADMIN_SURVEY_MOBILE_VERIFY(24, "admin-survey-mobile-verify", "后台问卷 - 手机号验证", null);

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(SmsSceneEnum::getScene).toArray(Integer[]::new);

    /**
     * 验证场景的编号
     */
    private final Integer scene;
    /**
     * 模版编码
     */
    private final String templateCode;
    /**
     * 描述
     */
    private final String description;
    /**
     * 允许通过统一登录、认证接口发送或校验短信的用户类型
     *
     * 非统一认证的业务专属场景为 null，例如问卷填写验证，避免被认证接口误放行
     */
    private final UserTypeEnum authUserType;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static SmsSceneEnum getCodeByScene(Integer scene) {
        return ArrayUtil.firstMatch(sceneEnum -> sceneEnum.getScene().equals(scene),
                values());
    }

}
