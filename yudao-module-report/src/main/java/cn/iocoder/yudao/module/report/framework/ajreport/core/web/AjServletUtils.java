package cn.iocoder.yudao.module.report.framework.ajreport.core.web;

import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.io.IOException;

/**
 * AJ 报表的 Servlet 工具类
 *
 * @author 芋道源码
 */
public final class AjServletUtils {

    /**
     * 请求属性：本次请求是匿名分享访问，见 {@link #markShareRequest()}
     */
    private static final String SHARE_REQUEST_ATTRIBUTE = AjServletUtils.class.getName() + ".SHARE_REQUEST";

    /**
     * 标记本次请求是匿名分享访问：分享接口校验访问令牌时调用，随请求结束失效。
     * 取数时据此不采用请求里碰巧带着的宿主登录身份（分享接口 PermitAll，带着管理后台的令牌访问时宿主仍会解析出登录用户）
     */
    public static void markShareRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            attributes.setAttribute(SHARE_REQUEST_ATTRIBUTE, Boolean.TRUE, RequestAttributes.SCOPE_REQUEST);
        }
    }

    /**
     * 本次请求是否匿名分享访问，见 {@link #markShareRequest()}
     */
    public static boolean isShareRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes != null
                && Boolean.TRUE.equals(attributes.getAttribute(SHARE_REQUEST_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST));
    }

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
