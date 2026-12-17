package cn.iocoder.yudao.module.ai1.enums.sandbox;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 沙箱远程 Runner 的 SSH 认证方式枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum AiSandboxSshAuthTypeEnum implements ArrayValuable<String> {

    PASSWORD("password", "密码"),
    PRIVATE_KEY("privateKey", "私钥");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiSandboxSshAuthTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isPassword(String type) {
        return ObjUtil.equal(PASSWORD.type, type);
    }

}
