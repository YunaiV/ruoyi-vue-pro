package cn.iocoder.yudao.module.report.framework.ajreport.core.web;

import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.function.Supplier;

/**
 * AJ 报表的 Servlet 工具类
 *
 * @author 芋道源码
 */
public final class AjServletUtils {

    // TODO @AI：是不是挪到 security 包？安全相关呀；
    /**
     * 当前线程正在执行匿名分享的取数，见 {@link #executeAsShare(Supplier)}
     */
    private static final ThreadLocal<Boolean> SHARE_EXECUTION = new ThreadLocal<>();

    // TODO @AI：是不是挪到 security 包？安全相关呀；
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

    // TODO @AI：是不是挪到 security 包？安全相关呀；
    /**
     * 当前是否在执行匿名分享的取数，见 {@link #executeAsShare(Supplier)}
     */
    public static boolean isShareExecution() {
        return Boolean.TRUE.equals(SHARE_EXECUTION.get());
    }

    // TODO @AI：挪到 core/util 包？
    /**
     * 输出已生成的文件：管理后台、匿名分享的 Excel 导出共用，鉴权和访问日志留在各自的接口上
     *
     * 不用宿主的 ServletUtils#writeAttachment：它先写内容再设响应头，内容超过响应缓冲区时响应已提交，之后的响应头不生效；
     * 而且内容类型固定为 application/octet-stream。这里先设置内容类型、附件名（UTF-8 编码）、内容长度，再写内容
     *
     * @param response    响应
     * @param fileName    附件名
     * @param contentType 内容类型
     * @param content     文件内容
     */
    public static void writeAttachment(HttpServletResponse response, String fileName, String contentType,
                                       byte[] content) throws IOException {
        response.setContentType(contentType);
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8(fileName));
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

}
