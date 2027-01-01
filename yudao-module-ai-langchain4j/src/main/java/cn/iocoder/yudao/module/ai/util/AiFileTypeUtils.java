package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;

import java.util.Locale;
import java.util.Set;

/**
 * 文件类型 Utils
 *
 * @author 芋道源码
 */
@Slf4j
public class AiFileTypeUtils {

    /**
     * 文件类型识别器：按文件内容识别 mineType
     */
    private static final Tika TIKA = new Tika();

    /**
     * 位图的 mineType：浏览器、视觉模型都能直接使用
     */
    private static final Set<String> RASTER_IMAGE_MINE_TYPES = SetUtils.asSet(
            "image/png", "image/jpeg", "image/gif", "image/bmp", "image/tiff", "image/webp");

    /**
     * 获得文件的 mineType，按文件内容识别
     *
     * @param data 文件内容
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(byte[] data) {
        return TIKA.detect(data);
    }

    /**
     * 已知文件名，获取文件类型，在某些情况下比通过字节数组准确，例如使用 jar 文件时，通过名字更为准确
     *
     * @param name 文件名
     * @return mineType 无法识别时会返回“application/octet-stream”
     */
    public static String getMineType(String name) {
        return TIKA.detect(name);
    }

    /**
     * 获得 mineType 对应的文件扩展名，例如说 image/jpeg 返回 jpg
     *
     * @param mineType 类型
     * @return 扩展名，不带点；无法识别时返回 null
     */
    public static String getExtension(String mineType) {
        if (StrUtil.isBlank(mineType)) {
            return null;
        }
        try {
            String extension = MimeTypes.getDefaultMimeTypes().forName(mineType).getExtension();
            return StrUtil.emptyToNull(StrUtil.removePrefix(extension, "."));
        } catch (MimeTypeException e) {
            return null;
        }
    }

    /**
     * 获得位图扩展名对应的 mineType，例如说 jpg 返回 image/jpeg
     *
     * @param extension 扩展名，可带点，忽略大小写
     * @return mineType；EMF / WMF / SVG 等矢量图或非图片时返回 null
     */
    public static String getRasterImageMineType(String extension) {
        if (StrUtil.isBlank(extension)) {
            return null;
        }
        String mineType = getMineType("file." + StrUtil.removePrefix(extension, ".").toLowerCase(Locale.ROOT));
        return RASTER_IMAGE_MINE_TYPES.contains(mineType) ? mineType : null;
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

}
