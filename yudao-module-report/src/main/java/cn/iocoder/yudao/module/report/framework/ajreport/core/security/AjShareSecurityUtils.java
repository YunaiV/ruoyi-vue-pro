package cn.iocoder.yudao.module.report.framework.ajreport.core.security;

import java.util.function.Supplier;

/**
 * AJ 报表匿名分享的安全工具类：标记当前线程按匿名分享取数，取数时不采用线程里的宿主登录身份
 *
 * @author 芋道源码
 */
public final class AjShareSecurityUtils {

    /**
     * 当前线程正在执行匿名分享的取数，见 {@link #executeAsShare(Supplier)}
     */
    private static final ThreadLocal<Boolean> SHARE_EXECUTION = new ThreadLocal<>();

    /**
     * 按匿名分享访问执行：匿名分享的 ForShare 服务方法（Excel 预览、导出，大屏取数）用它包住取数，执行完恢复。
     * 取数时据此不采用线程里碰巧带着的宿主登录身份（分享接口 PermitAll，带着管理后台的令牌访问时宿主仍会解析出登录用户）；
     * 按线程标记，不依赖请求上下文，直接调用服务时同样生效
     *
     * @param supplier 取数
     * @return 取数结果
     */
    public static <T> T executeAsShare(Supplier<T> supplier) {
        if (Boolean.TRUE.equals(SHARE_EXECUTION.get())) {
            return supplier.get();
        }
        SHARE_EXECUTION.set(Boolean.TRUE);
        try {
            return supplier.get();
        } finally {
            SHARE_EXECUTION.remove();
        }
    }

    /**
     * 当前是否在执行匿名分享的取数，见 {@link #executeAsShare(Supplier)}
     */
    public static boolean isShareExecution() {
        return Boolean.TRUE.equals(SHARE_EXECUTION.get());
    }

}
