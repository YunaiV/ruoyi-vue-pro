package cn.iocoder.yudao.framework.common.util.servlet;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.servlet.JakartaServletUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;

/**
 * 客户端工具类
 *
 * @author 芋道源码
 */
public class ServletUtils {

    /**
     * 返回 JSON 字符串
     *
     * @param response 响应
     * @param object   对象，会序列化成 JSON 字符串
     */
    @SuppressWarnings("deprecation") // 必须使用 APPLICATION_JSON_UTF8_VALUE，否则会乱码
    public static void writeJSON(HttpServletResponse response, Object object) {
        String content = JsonUtils.toJsonString(object);
        JakartaServletUtil.write(response, content, MediaType.APPLICATION_JSON_UTF8_VALUE);
    }

    /**
     * @param request 请求
     * @return ua
     */
    public static String getUserAgent(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        return ua != null ? ua : "";
    }

    /**
     * 获得指定名称的 Cookie
     *
     * @param request 请求
     * @param name Cookie 名称
     * @return Cookie，不存在时返回 null
     */
    public static Cookie getCookie(HttpServletRequest request, String name) {
        return JakartaServletUtil.getCookie(request, name);
    }

    /**
     * 写入 Cookie
     *
     * @param response 响应
     * @param cookie Cookie
     */
    public static void addCookie(HttpServletResponse response, Cookie cookie) {
        JakartaServletUtil.addCookie(response, cookie);
    }

    /**
     * 获得请求
     *
     * @return HttpServletRequest
     */
    public static HttpServletRequest getRequest() {
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        if (!(requestAttributes instanceof ServletRequestAttributes)) {
            return null;
        }
        return ((ServletRequestAttributes) requestAttributes).getRequest();
    }

    public static String getUserAgent() {
        HttpServletRequest request = getRequest();
        if (request == null) {
            return null;
        }
        return getUserAgent(request);
    }

    public static String getClientIP() {
        HttpServletRequest request = getRequest();
        if (request == null) {
            return null;
        }
        return JakartaServletUtil.getClientIP(request);
    }

    public static boolean isJsonRequest(ServletRequest request) {
        return StrUtil.startWithIgnoreCase(request.getContentType(), MediaType.APPLICATION_JSON_VALUE);
    }

    public static String getBody(HttpServletRequest request) {
        // 只有在 json 请求在读取，因为只有 CacheRequestBodyFilter 才会进行缓存，支持重复读取
        if (isJsonRequest(request)) {
            return JakartaServletUtil.getBody(request);
        }
        return null;
    }

    public static byte[] getBodyBytes(HttpServletRequest request) {
        // 只有在 json 请求在读取，因为只有 CacheRequestBodyFilter 才会进行缓存，支持重复读取
        if (isJsonRequest(request)) {
            return JakartaServletUtil.getBodyBytes(request);
        }
        return null;
    }

    public static String getClientIP(HttpServletRequest request) {
        return JakartaServletUtil.getClientIP(request);
    }

    public static Map<String, String> getParamMap(HttpServletRequest request) {
        return JakartaServletUtil.getParamMap(request);
    }

    public static Map<String, String> getHeaderMap(HttpServletRequest request) {
        return JakartaServletUtil.getHeaderMap(request);
    }

    /**
     * 输出附件，内容类型为 application/octet-stream
     *
     * @param response 响应
     * @param filename 附件名
     * @param content  文件内容
     */
    public static void writeAttachment(HttpServletResponse response, String filename, byte[] content)
            throws IOException {
        writeAttachment(response, filename, MediaType.APPLICATION_OCTET_STREAM_VALUE, content);
    }

    /**
     * 输出附件，由浏览器下载
     *
     * @param response    响应
     * @param filename    附件名
     * @param contentType 内容类型
     * @param content     文件内容
     */
    public static void writeAttachment(HttpServletResponse response, String filename, String contentType,
                                       byte[] content) throws IOException {
        writeContent(response, "attachment", filename, contentType, content);
    }

    /**
     * 输出附件，由浏览器下载：从文件流式写出，不整个读进内存
     *
     * @param response    响应
     * @param filename    附件名
     * @param contentType 内容类型
     * @param file        文件
     * @param deleteFile  是否在输出后删除文件；为 true 时，下载中断也会删除，用于临时文件
     */
    public static void writeAttachment(HttpServletResponse response, String filename, String contentType,
                                       File file, boolean deleteFile) throws IOException {
        try {
            response.setContentLengthLong(file.length());
            FileUtil.writeToStream(file, getAttachmentOutputStream(response, filename, contentType));
        } finally {
            if (deleteFile) {
                FileUtil.del(file);
            }
        }
    }

    /**
     * 设置附件下载的响应头，返回响应流：由调用方流式写出内容，不整个读进内存
     *
     * 内容长度未知时不设置；已知时，调用方可在写内容前通过 {@link HttpServletResponse#setContentLengthLong(long)} 设置
     *
     * @param response    响应
     * @param filename    附件名
     * @param contentType 内容类型
     * @return 响应流
     */
    public static OutputStream getAttachmentOutputStream(HttpServletResponse response, String filename,
                                                         String contentType) throws IOException {
        writeHeader(response, "attachment", filename, contentType);
        return response.getOutputStream();
    }

    /**
     * 输出在浏览器里直接打开的文件，例如打印用的 PDF
     *
     * @param response    响应
     * @param filename    文件名
     * @param contentType 内容类型
     * @param content     文件内容
     */
    public static void writeInline(HttpServletResponse response, String filename, String contentType,
                                   byte[] content) throws IOException {
        writeContent(response, "inline", filename, contentType, content);
    }

    /**
     * 设置响应头、内容长度后，再输出文件内容
     */
    private static void writeContent(HttpServletResponse response, String dispositionType, String filename,
                                     String contentType, byte[] content) throws IOException {
        writeHeader(response, dispositionType, filename, contentType);
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    /**
     * 设置内容类型、Content-Disposition（文件名按 UTF-8 编码）
     *
     * 响应头必须在写内容之前设置：内容超过响应缓冲区时，响应会被提交，之后再设置的响应头不生效
     */
    private static void writeHeader(HttpServletResponse response, String dispositionType, String filename, String contentType) {
        response.setContentType(contentType);
        response.addHeader("Content-Disposition", dispositionType + ";filename=" + HttpUtils.encodeUtf8(filename));
    }

}
