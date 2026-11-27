package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.img.ImgUtil;
import cn.hutool.core.io.FastByteArrayOutputStream;
import cn.hutool.core.io.FileMagicNumber;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.net.url.UrlBuilder;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.Header;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.utils.FilePathUtils;
import cn.iocoder.yudao.module.infra.service.file.FileConfigService;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.sl.usermodel.PictureData;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;

import javax.imageio.ImageIO;
import javax.net.ssl.HttpsURLConnection;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 文档的工具类
 *
 * 1. 读取：读取文件的文本，供知识库、对话附件、PPT 材料等使用；下载用户填写的远程链接、文档中的外链图片
 * 2. 生成：每页一张整页图，拼接 PPTX、PDF，供 PPT 导出使用。没有文本框、备注；PDF 没有文本层；
 *    页面统一为 16:9（960x540 pt），图片等比缩放、居中，不裁剪
 *
 * @author 芋道源码
 */
@Slf4j
public class AiDocumentUtils {

    /**
     * 页面宽度（pt）
     */
    private static final int PAGE_WIDTH = 960;
    /**
     * 页面高度（pt）
     */
    private static final int PAGE_HEIGHT = 540;
    /**
     * 下载远程链接时最多跟随的重定向次数
     */
    private static final int DOWNLOAD_MAX_REDIRECTS = 3;

    // ========== 读取 ==========

    /**
     * 读取 URL 内容：下载文件后，使用 Tika 读取文本
     *
     * @param url URL
     * @return 内容
     */
    public static String readUrl(String url) {
        // 下载文件
        ByteArrayResource resource;
        try {
            byte[] bytes = HttpUtil.downloadBytes(url);
            if (bytes.length == 0) {
                throw exception(KNOWLEDGE_DOCUMENT_FILE_EMPTY);
            }
            resource = new ByteArrayResource(bytes);
        } catch (Exception e) {
            log.error("[readUrl][url({}) 读取失败]", url, e);
            throw exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL);
        }

        // 读取文件
        return readText(resource);
    }

    /**
     * 读取已下载的文件字节：使用 Tika 读取文本；字节由调用方从文件存储或 {@link #downloadUrl} 读取
     *
     * @param bytes 文件内容
     * @return 内容
     */
    public static String readBytes(byte[] bytes) {
        if (ArrayUtil.isEmpty(bytes)) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_EMPTY);
        }
        return readText(new ByteArrayResource(bytes));
    }

    private static String readText(ByteArrayResource resource) {
        TikaDocumentReader loader = new TikaDocumentReader(resource);
        List<Document> documents = loader.get();
        Document document = CollUtil.getFirst(documents);
        if (document == null || StrUtil.isEmpty(document.getText())) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_READ_FAIL);
        }
        return document.getText();
    }

    // ========== 下载 ==========

// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    /**
     * 下载远程链接：只允许 http(s)，不访问本机、内网地址，重定向逐跳校验，超过大小上限时拒绝
     *
     * @param url            地址
     * @param maxBytes       最大字节数
     * @param connectTimeout 连接超时
     * @param readTimeout    读取超时（两次读到数据之间的最长等待）
     * @return 内容
     */
    public static byte[] downloadUrl(String url, long maxBytes, Duration connectTimeout, Duration readTimeout) {
        String current = StrUtil.trimToEmpty(url);
        for (int i = 0; i <= DOWNLOAD_MAX_REDIRECTS; i++) {
            validateDownloadUrl(current);
            // 不编码地址，避免改变签名参数；强制关闭自动重定向（setFollowRedirects(false) 不覆盖全局的重定向次数），由本方法逐跳校验
            HttpRequest request = HttpRequest.of(UrlBuilder.ofHttpWithoutEncode(current)).setMaxRedirectCount(0)
                    .setConnectionTimeout((int) connectTimeout.toMillis()).setReadTimeout((int) readTimeout.toMillis())
                    // 沿用 JVM 默认的证书与主机名校验（Hutool 默认信任任意主机名），不使用 Hutool 全局 Cookie
                    .setHostnameVerifier(HttpsURLConnection.getDefaultHostnameVerifier())
                    .setSSLSocketFactory(HttpsURLConnection.getDefaultSSLSocketFactory())
                    .disableCookie();
            try (HttpResponse response = request.executeAsync()) {
                if (HttpStatus.isRedirected(response.getStatus())) {
                    String location = response.header(Header.LOCATION);
                    if (StrUtil.isBlank(location)) {
                        break;
                    }
                    current = URI.create(current).resolve(location.trim()).toString();
                    continue;
                }
                if (!response.isOk()) {
                    log.warn("[downloadUrl][下载失败，状态码({})]", response.getStatus());
                    throw exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL);
                }
                if (response.contentLength() > maxBytes) {
                    throw exception(KNOWLEDGE_DOCUMENT_FILE_TOO_LARGE, maxBytes / 1024 / 1024);
                }
                return readLimited(response.bodyStream(), maxBytes);
            }
        }
        log.warn("[downloadUrl][重定向超过 {} 次或缺少跳转地址]", DOWNLOAD_MAX_REDIRECTS);
        throw exception(KNOWLEDGE_DOCUMENT_FILE_DOWNLOAD_FAIL);
    }

// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    /**
     * 读取至多 maxBytes 字节：多读 1 字节判断是否超限，不依赖 Content-Length
     *
     * @param in       输入流，由调用方关闭
     * @param maxBytes 最大字节数
     * @return 内容
     */
    public static byte[] readLimited(InputStream in, long maxBytes) {
        FastByteArrayOutputStream out = new FastByteArrayOutputStream();
        IoUtil.copy(in, out, IoUtil.DEFAULT_BUFFER_SIZE, maxBytes + 1, null);
        if (out.size() > maxBytes) {
            throw exception(KNOWLEDGE_DOCUMENT_FILE_TOO_LARGE, maxBytes / 1024 / 1024);
        }
        return out.toByteArray();
    }

    // TODO @AI：感觉有点过度了；简化下；
// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    private static void validateDownloadUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw exception(KNOWLEDGE_DOCUMENT_URL_FORBIDDEN, "地址格式不正确");
        }
        String scheme = StrUtil.nullToEmpty(uri.getScheme()).toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (!("http".equals(scheme) || "https".equals(scheme)) || StrUtil.isBlank(host) || uri.getRawUserInfo() != null) {
            throw exception(KNOWLEDGE_DOCUMENT_URL_FORBIDDEN, "仅支持 http、https 地址");
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (isPrivateAddress(address)) {
                    throw exception(KNOWLEDGE_DOCUMENT_URL_FORBIDDEN, "不允许访问内网或本机地址：" + host);
                }
            }
        } catch (UnknownHostException ex) {
            throw exception(KNOWLEDGE_DOCUMENT_URL_FORBIDDEN, "无法解析主机：" + host);
        }
    }

    // TODO @AI：感觉有点过度了；简化下；
// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    static boolean isPrivateAddress(InetAddress address) {
        return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()
                // IPv6 唯一本地地址 fc00::/7
                || (address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc);
    }

    // ========== 文件服务 ==========

    // TODO @AI：感觉有点过度了；简化下；
    /**
     * 按访问地址获得已登记的文件：忽略地址中的查询参数（例如私有桶的签名参数）
     *
     * @param fileMapper 文件 Mapper
     * @param url        完整的文件访问地址
     * @return 文件；地址不是文件服务登记的文件时返回 null
     */
// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    public static FileDO getManagedFile(FileMapper fileMapper, String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        return fileMapper.selectFirstOne(FileDO::getUrl, HttpUtils.removeUrlQuery(url));
    }

    /**
     * 生成已登记文件的预签名地址：使用文件所属的存储配置，按登记的存储路径签名，不会把任意地址当作对象 key；
     * 不支持预签名的存储（例如本地、数据库），直接返回文件地址
     *
     * @param fileConfigService 文件配置 Service
     * @param file              已登记的文件，见 {@link #getManagedFile(FileMapper, String)}
     * @return 文件预签名地址
     */
    // TODO @AI：不要通过这些，通过 url 下载就行了；不过度噢；
// TODO @AI：这个类的方法，下载回归正常。一些 max 看看是不是也去掉；；；略微过度了！！！
    public static String presignManagedFile(FileConfigService fileConfigService, FileDO file) {
        FilePathUtils.validatePath(file.getPath());
        FileClient client = fileConfigService.getFileClient(file.getConfigId());
        Assert.notNull(client, "客户端({}) 不能为空", file.getConfigId());
        try {
            return client.presignGetUrl(file.getPath(), null);
        } catch (UnsupportedOperationException e) {
            return file.getUrl();
        }
    }

    // ========== 生成 ==========

    /**
     * 拼接 PPTX：每页一张图
     *
     * @param images 每页的图片，按页码排序
     * @return PPTX 文件内容
     */
    public static byte[] buildPptx(List<byte[]> images) throws IOException {
        try (XMLSlideShow ppt = new XMLSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 1. 页面尺寸：16:9
            ppt.setPageSize(new Dimension(PAGE_WIDTH, PAGE_HEIGHT));
            // 2. 逐页添加：每页一张图，等比缩放、居中
            for (int i = 0; i < images.size(); i++) {
                byte[] image = normalizeImage(images.get(i), i + 1);
                XSLFPictureData pictureData = ppt.addPicture(image, FileMagicNumber.JPEG.match(image)
                        ? PictureData.PictureType.JPEG : PictureData.PictureType.PNG);
                XSLFPictureShape picture = ppt.createSlide().createPicture(pictureData);
                Dimension size = pictureData.getImageDimension();
                picture.setAnchor(fitPage(size.getWidth(), size.getHeight()));
            }
            // 3. 输出
            ppt.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 拼接 PDF：每页一张图
     *
     * @param images 每页的图片，按页码排序
     * @return PDF 文件内容
     */
    public static byte[] buildPdf(List<byte[]> images) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 1. 逐页添加：页面 16:9，每页一张图，等比缩放、居中
            for (int i = 0; i < images.size(); i++) {
                PDPage page = new PDPage(new PDRectangle(PAGE_WIDTH, PAGE_HEIGHT));
                document.addPage(page);
                PDImageXObject image = PDImageXObject.createFromByteArray(document,
                        normalizeImage(images.get(i), i + 1), "slide-" + (i + 1));
                Rectangle2D anchor = fitPage(image.getWidth(), image.getHeight());
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.drawImage(image, (float) anchor.getX(), (float) anchor.getY(),
                            (float) anchor.getWidth(), (float) anchor.getHeight());
                }
            }
            // 2. 输出
            document.save(out);
            return out.toByteArray();
        }
    }

    /**
     * 计算图片在页面中的位置：等比缩放到页面内，居中
     *
     * @param width 图片宽度
     * @param height 图片高度
     * @return 位置
     */
    public static Rectangle2D fitPage(double width, double height) {
        double scale = Math.min(PAGE_WIDTH / width, PAGE_HEIGHT / height);
        double fitWidth = width * scale;
        double fitHeight = height * scale;
        return new Rectangle2D.Double((PAGE_WIDTH - fitWidth) / 2, (PAGE_HEIGHT - fitHeight) / 2, fitWidth, fitHeight);
    }

    /**
     * 统一图片格式：PNG、JPEG 原样返回；其它 JDK 可读的格式（GIF、BMP 等）转为 PNG
     *
     * @param image 图片
     * @param index 页码，用于错误提示
     * @return PNG 或 JPEG 图片
     */
    private static byte[] normalizeImage(byte[] image, int index) throws IOException {
        // 1. PNG、JPEG：原样返回
        if (FileMagicNumber.PNG.match(image) || FileMagicNumber.JPEG.match(image)) {
            return image;
        }
        // 2. 其它格式：JDK 可读的转为 PNG，不可读的提示不支持
        BufferedImage bufferedImage = ImageIO.read(IoUtil.toStream(image));
        if (bufferedImage == null) {
            throw new IllegalArgumentException(StrUtil.format("第 {} 页图片格式不支持（仅支持 PNG、JPEG、GIF、BMP）", index));
        }
        return ImgUtil.toBytes(bufferedImage, ImgUtil.IMAGE_TYPE_PNG);
    }

}
