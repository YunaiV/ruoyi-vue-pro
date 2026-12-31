package cn.iocoder.yudao.module.infra.framework.file.core.utils;

import cn.hutool.core.io.IoUtil;
import com.google.common.io.ByteStreams;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import com.google.common.annotations.VisibleForTesting;
import javax.servlet.http.HttpServletResponse;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.io.LookaheadInputStream;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 文件类型 Utils
 *
 * @author 芋道源码
 */
@Slf4j
public class FileTypeUtils {

    /**
     * 文件类型探测器
     */
    private static final Tika TIKA = new Tika();

    /**
     * 通过文件流探测类型时，最多读取的文件头部字节数
     *
     * 目的：探测只缓冲有限的头部，避免大文件整体读入内存
     */
    private static final int DETECT_LIMIT = 256 * 1024;

    /**
     * 获得文件的 mineType，对于 doc，jar 等文件会有误差
     *
     * @param data 文件内容
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(byte[] data) {
        return detectContent(data, null);
    }

    /**
     * 已知文件名，获取文件类型，在某些情况下比通过字节数组准确，例如使用 jar 文件时，通过名字更为准确
     *
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(String name) {
        return detectByName(name);
    }

    /**
     * 在拥有文件和数据的情况下，最好使用此方法，最为准确
     *
     * @param data 文件内容
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(byte[] data, String name) {
        return detectContent(data, name);
    }

    /**
     * 通过文件流和文件名获得 mineType，只读取文件头部，读取后重置到原位置，不会吞掉已读取的内容
     *
     * @param data 文件流，必须支持 mark / reset
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    @SneakyThrows
    public static String getMineType(InputStream data, String name) {
        Assert.isTrue(data.markSupported(), "文件流必须支持 mark / reset");
        // 关闭 LookaheadInputStream 时，会将 data 重置到读取前的位置
        // 注意：读取、重置失败时直接抛出，不能按文件名兜底，否则后续输出的内容会缺失头部
        byte[] head;
        try (InputStream lookahead = new LookaheadInputStream(data, DETECT_LIMIT)) {
            head = readHead(lookahead);
        }
        return detectContent(head, name);
    }

    /**
     * 读取文件头部，最多 {@link #DETECT_LIMIT} 字节
     *
     * 不使用 Hutool 的 IoUtil.readBytes：它会把 IOException 包装成 IORuntimeException，调用方拿不到原异常
     *
     * @param in 文件流
     * @return 文件头部
     */
    private static byte[] readHead(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[IoUtil.DEFAULT_BUFFER_SIZE];
        int remaining = DETECT_LIMIT;
        int count;
        while (remaining > 0 && (count = in.read(buffer, 0, Math.min(buffer.length, remaining))) != -1) {
            out.write(buffer, 0, count);
            remaining -= count;
        }
        return out.toByteArray();
    }

    private static String detectContent(byte[] data, String name) {
        return detectContent(TIKA, data, name);
    }

    /**
     * 按内容和文件名识别，失败时只按文件名识别
     *
     * 例如说：Tika 4 的 Detector 接口与 classpath 上旧的 {@code org.gagravarr.tika.OggDetector} 不兼容，
     * 识别时抛出 AbstractMethodError（LinkageError），会把正常的文件上传、下载打成 500
     */
    @VisibleForTesting
    static String detectContent(Tika tika, byte[] data, String name) {
        try {
            return name == null ? tika.detect(data) : tika.detect(data, name);
        } catch (Exception | LinkageError ex) {
            log.warn("[detectContent][按内容识别文件({})类型失败，改为按文件名识别]", name, ex);
            return detectByName(name);
        }
    }

    /**
     * 只按扩展名识别，不能调用 {@link Tika#detect(String)}：该方法同样会调用全部 SPI Detector
     */
    private static String detectByName(String name) {
        if (StrUtil.isBlank(name)) {
            return MimeTypes.OCTET_STREAM;
        }
        return MimeTypes.getDefaultMimeTypes().getMimeType(name).getName();
    }

    /**
     * 根据 mineType 获得文件后缀
     *
     * 注意：如果获取不到，或者发生异常，都返回 null
     *
     * @param mineType 类型
     * @return 后缀，例如说 .pdf
     */
    public static String getExtension(String mineType) {
        try {
            return MimeTypes.getDefaultMimeTypes().forName(mineType).getExtension();
        } catch (MimeTypeException e) {
            log.warn("[getExtension][获取文件后缀({}) 失败]", mineType, e);
            return null;
        }
    }

    /**
     * 返回附件
     *
     * @param response 响应
     * @param filename 文件名
     * @param content  附件内容
     */
    public static void writeAttachment(HttpServletResponse response, String filename, byte[] content) throws IOException {
        // 设置 header 和 contentType
        String mineType = getMineType(content, filename);
        // 文件名可能伪装，按内容识别为 SVG、HTML、XML 等可携带脚本的类型时，以内容为准
        String contentMineType = getMineType(content);
        if (!isScriptable(mineType) && isScriptable(contentMineType)) {
            mineType = contentMineType;
        }
        response.setContentType(mineType);
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 设置内容显示、下载文件名：https://www.cnblogs.com/wq-9/articles/12165056.html
        if (isImage(mineType) && !isScriptable(mineType)) {
            // 参见 https://github.com/YunaiV/ruoyi-vue-pro/issues/692 讨论
            response.setHeader("Content-Disposition", buildContentDisposition("inline", filename));
        } else {
            // SVG 等可携带脚本的文件：直接打开时按附件下载；保留原类型，页面中作为图片引用时仍可显示
            response.setHeader("Content-Disposition", buildContentDisposition("attachment", filename));
            // 被 object、embed 等嵌入时，按沙箱执行，禁止脚本、隔离来源
            if (isScriptable(mineType)) {
                response.setHeader("Content-Security-Policy", "sandbox");
            }
        }
        // 针对 video 的特殊处理，解决视频地址在移动端播放的兼容性问题
        if (StrUtil.containsIgnoreCase(mineType, "video")) {
            response.setHeader("Accept-Ranges", "bytes");
            response.setHeader("Content-Length", String.valueOf(content.length));
        }
        // 输出附件
        IoUtil.write(response.getOutputStream(), false, content);
    }

    /**
     * 返回附件，边读边写，不把整个文件读入内存
     *
     * 注意：流式输出不设置 Content-Length 和 Accept-Ranges：真实长度未知时不能凭空声明，且不支持 Range 分段请求，
     * 带 Range 的请求仍返回完整内容
     *
     * @param response 响应
     * @param filename 文件名
     * @param content  附件内容，由调用方关闭
     */
    public static void writeAttachment(HttpServletResponse response, String filename, InputStream content) throws IOException {
        // 设置 header 和 contentType：按文件头部和文件名探测类型
        InputStream input = content.markSupported() ? content : new BufferedInputStream(content);
        String mineType = getMineType(input, filename);
        // 文件名可能伪装，按内容识别为 SVG、HTML、XML 等可携带脚本的类型时，以内容为准
        String contentMineType = getMineType(input, null);
        if (!isScriptable(mineType) && isScriptable(contentMineType)) {
            mineType = contentMineType;
        }
        response.setContentType(mineType);
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 设置内容显示、下载文件名：普通图片 inline，其它 attachment
        if (isImage(mineType) && !isScriptable(mineType)) {
            response.setHeader("Content-Disposition", buildContentDisposition("inline", filename));
        } else {
            // SVG 等可携带脚本的文件：直接打开时按附件下载；保留原类型，页面中作为图片引用时仍可显示
            response.setHeader("Content-Disposition", buildContentDisposition("attachment", filename));
            // 被 object、embed 等嵌入时，按沙箱执行，禁止脚本、隔离来源
            if (isScriptable(mineType)) {
                response.setHeader("Content-Security-Policy", "sandbox");
            }
        }
        // 输出附件
        IoUtil.copy(input, response.getOutputStream());
    }

    /**
     * 拼接 Content-Disposition 响应头
     *
     * filename* 携带 UTF-8 编码的完整文件名，供支持 RFC 5987 的浏览器使用。
     * filename 携带 ASCII 兜底文件名，兼容不识别 filename* 的旧客户端。
     *
     * @param dispositionType inline 或 attachment
     * @param filename        原始文件名
     * @return 响应头的值
     */
    private static String buildContentDisposition(String dispositionType, String filename) {
        return StrUtil.format("{};filename=\"{}\";filename*=UTF-8''{}",
                dispositionType, buildFallbackFilename(filename), HttpUtils.encodeUrlPathSegment(filename));
    }

    /**
     * 构建 filename 参数使用的 ASCII 兜底文件名
     *
     * 文件名放在双引号里，所以双引号和反斜杠要转义，否则会截断或破坏响应头。
     * 控制字符和非 ASCII 字符替换为 _，避免响应头注入和旧客户端乱码。
     * 文件名为空时使用 download。
     *
     * @param filename 原始文件名
     * @return 只含可见 ASCII 字符的文件名
     */
    private static String buildFallbackFilename(String filename) {
        if (StrUtil.isEmpty(filename)) {
            return "download";
        }
        StringBuilder result = new StringBuilder(filename.length());
        for (int i = 0; i < filename.length(); i++) {
            char ch = filename.charAt(i);
            if (ch == '"' || ch == '\\') {
                result.append('\\').append(ch);
            } else if (ch >= 0x20 && ch <= 0x7E) {
                result.append(ch);
            } else {
                result.append('_');
            }
        }
        return result.toString();
    }

    /**
     * 判断是否是图片
     *
     * @param mineType 类型
     * @return 是否是图片
     */
    public static boolean isImage(String mineType) {
        return StrUtil.startWith(mineType, "image/");
    }

    /**
     * 判断是否是可携带脚本的类型，例如说 SVG、HTML、XHTML、XML，同源直接打开时会执行其中的脚本
     *
     * 注意：Office 的 openxmlformats 类型以 document、sheet 等结尾，不属于此类
     *
     * @param mineType 类型
     * @return 是否可携带脚本
     */
    public static boolean isScriptable(String mineType) {
        return StrUtil.containsAnyIgnoreCase(mineType, "svg", "html") || StrUtil.endWithIgnoreCase(mineType, "xml");
    }

}
