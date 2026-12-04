package cn.iocoder.yudao.module.report.framework.ajreport.core.security;

import java.util.function.Supplier;

/**
 * AJ 报表取数的安全工具类：按线程标记当前取数的访问方式，由数据集取数读取
 * 1. 匿名分享：不采用线程里的宿主登录身份，见 {@link #executeAsShare(Supplier)}
 * 2. 只接受数据集声明的参数：没有设计权限的登录用户看表，见 {@link #executeWithDeclaredParams(Supplier)}
 *
 * @author 芋道源码
 */
public final class AjShareSecurityUtils {

    /**
     * 当前线程正在执行匿名分享的取数，见 {@link #executeAsShare(Supplier)}
     */
    private static final ThreadLocal<Boolean> SHARE_EXECUTION = new ThreadLocal<>();
    /**
     * 当前线程的取数只接受数据集声明的参数：没有报表设计权限的登录看表取数时置位，见 {@link #executeWithDeclaredParams(Supplier)}。
     * 与匿名分享的区别：只限参数范围，登录身份照常
     */
    private static final ThreadLocal<Boolean> DECLARED_PARAMS_ONLY = new ThreadLocal<>();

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

    /**
     * 按「只接受数据集声明的参数」执行：登录看表（大屏、Excel、PDF、Word 的预览与导出）时，
     * 没有报表设计权限（见 AjReportService#validateReportViewable）的用它包住取数，执行完恢复。
     * 请求参数只保留数据集声明的参数和分页参数，其余丢弃，见 AjDataSetServiceImpl#filterShareContext。
     * 原因：参数值虽只作为绑定值，但 SQL 里没声明的 ${变量}、--#if 指令、前置处理脚本仍会读取请求参数，
     * 不过滤时看表的人可以传入数据集作者没开放的变量，改变取数结果。
     * 有报表设计权限的走设计入口，同样不限登记的数据集，按设计调试放开参数范围；这不代表有数据集的修改权限。
     * 与匿名分享的区别：仍采用登录身份，登录用户变量、结果缓存照常；
     * 按线程标记，Excel 单元格展开等深层取数不用逐层传参
     *
     * @param supplier 取数
     * @return 取数结果
     */
    public static <T> T executeWithDeclaredParams(Supplier<T> supplier) {
        if (Boolean.TRUE.equals(DECLARED_PARAMS_ONLY.get())) {
            return supplier.get();
        }
        DECLARED_PARAMS_ONLY.set(Boolean.TRUE);
        try {
            return supplier.get();
        } finally {
            DECLARED_PARAMS_ONLY.remove();
        }
    }

    /**
     * 当前取数是否只接受数据集声明的参数和分页参数：匿名分享同样限制，或在 {@link #executeWithDeclaredParams(Supplier)} 里
     */
    public static boolean isDeclaredParamsOnly() {
        return isShareExecution() || Boolean.TRUE.equals(DECLARED_PARAMS_ONLY.get());
    }

}
