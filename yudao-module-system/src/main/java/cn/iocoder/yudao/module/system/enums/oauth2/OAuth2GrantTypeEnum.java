package cn.iocoder.yudao.module.system.enums.oauth2;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * OAuth2 授权类型（模式）的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum OAuth2GrantTypeEnum implements ArrayValuable<String> {

    PASSWORD("password"), // 密码模式
    AUTHORIZATION_CODE("authorization_code"), // 授权码模式
    IMPLICIT("implicit"), // 简化模式
    CLIENT_CREDENTIALS("client_credentials"), // 客户端模式
    REFRESH_TOKEN("refresh_token"), // 刷新模式
    ;

    public static final String[] ARRAYS = Arrays.stream(values()).map(OAuth2GrantTypeEnum::getGrantType).toArray(String[]::new);

    /**
     * 授权类型
     */
    private final String grantType;

    public static OAuth2GrantTypeEnum getByGrantType(String grantType) {
        return ArrayUtil.firstMatch(o -> o.getGrantType().equals(grantType), values());
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
