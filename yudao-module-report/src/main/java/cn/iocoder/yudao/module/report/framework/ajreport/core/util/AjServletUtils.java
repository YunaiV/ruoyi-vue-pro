package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * AJ 报表的 Servlet 工具类
 *
 * @author 芋道源码
 */
public final class AjServletUtils {

    // TODO @AI：挪到 core/util 包？DONE：本类只保留输出附件，已挪到 core/util；匿名分享取数的线程标记拆到 core/security 的 AjShareSecurityUtils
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

    /**
     * 输出在浏览器里直接打开的文件（如打印用的 PDF）：同 {@link #writeAttachment}，Content-Disposition 为 inline
     *
     * @param response    响应
     * @param fileName    文件名
     * @param contentType 内容类型
     * @param content     文件内容
     */
    public static void writeInline(HttpServletResponse response, String fileName, String contentType,
                                   byte[] content) throws IOException {
        response.setContentType(contentType);
        response.addHeader("Content-Disposition", "inline;filename=" + HttpUtils.encodeUtf8(fileName));
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

}
