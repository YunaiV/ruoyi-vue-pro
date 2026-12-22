package cn.iocoder.yudao.module.pay.framework.pay.core.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 支付 UI 展示模式
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum PayOrderDisplayModeEnum implements ArrayValuable<String> {

    URL("url"), // Redirect 跳转链接的方式
    IFRAME("iframe"), // IFrame 内嵌链接的方式【目前暂时用不到】
    FORM("form"), // HTML 表单提交
    QR_CODE("qr_code"), // 二维码的文字内容
    QR_CODE_URL("qr_code_url"), // 二维码的图片链接
    BAR_CODE("bar_code"), // 条形码
    APP("app"), // 应用：Android、iOS、微信小程序、微信公众号等，需要做自定义处理的
    ;

    public static final String[] ARRAYS = Arrays.stream(values()).map(PayOrderDisplayModeEnum::getMode).toArray(String[]::new);

    /**
     * 展示模式
     */
    private final String mode;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
