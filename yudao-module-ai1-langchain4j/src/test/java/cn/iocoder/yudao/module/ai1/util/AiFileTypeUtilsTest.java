package cn.iocoder.yudao.module.ai1.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiFileTypeUtils} 的单元测试：按内容、按文件名识别，无法识别时的默认值，扩展名与位图类型，是否图片
 *
 * @author 芋道源码
 */
public class AiFileTypeUtilsTest {

    @Test
    public void testGetMineType_data() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R'};
        assertEquals("image/png", AiFileTypeUtils.getMineType(png));
        assertEquals("application/pdf", AiFileTypeUtils.getMineType("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("application/octet-stream", AiFileTypeUtils.getMineType(new byte[]{0x00, 0x01, 0x02, (byte) 0xFE}));
    }

    @Test
    public void testGetMineType_name() {
        assertEquals("audio/mpeg", AiFileTypeUtils.getMineType("song.mp3"));
        assertEquals("image/jpeg", AiFileTypeUtils.getMineType("https://a.com/b/photo.JPG"));
        assertEquals("application/octet-stream", AiFileTypeUtils.getMineType("unknown.zzz-not-a-type"));
    }

    @Test
    public void testGetExtension() {
        assertEquals("png", AiFileTypeUtils.getExtension("image/png"));
        assertEquals("jpg", AiFileTypeUtils.getExtension("image/jpeg"));
        assertEquals("webp", AiFileTypeUtils.getExtension("image/webp"));
        assertNull(AiFileTypeUtils.getExtension("image/x-not-a-type"));
        assertNull(AiFileTypeUtils.getExtension(null));
    }

    @Test
    public void testGetRasterImageMineType() {
        assertEquals("image/png", AiFileTypeUtils.getRasterImageMineType("png"));
        assertEquals("image/jpeg", AiFileTypeUtils.getRasterImageMineType(".JPEG"));
        assertEquals("image/jpeg", AiFileTypeUtils.getRasterImageMineType("jpg"));
        assertEquals("image/gif", AiFileTypeUtils.getRasterImageMineType("gif"));
        assertEquals("image/bmp", AiFileTypeUtils.getRasterImageMineType("bmp"));
        assertEquals("image/tiff", AiFileTypeUtils.getRasterImageMineType("tif"));
        assertEquals("image/webp", AiFileTypeUtils.getRasterImageMineType("webp"));
        // 矢量图、非图片、空
        assertNull(AiFileTypeUtils.getRasterImageMineType("emf"));
        assertNull(AiFileTypeUtils.getRasterImageMineType("wmf"));
        assertNull(AiFileTypeUtils.getRasterImageMineType("svg"));
        assertNull(AiFileTypeUtils.getRasterImageMineType("pdf"));
        assertNull(AiFileTypeUtils.getRasterImageMineType(null));
    }

    @Test
    public void testIsImage() {
        assertTrue(AiFileTypeUtils.isImage("image/webp"));
        assertFalse(AiFileTypeUtils.isImage("application/pdf"));
        assertFalse(AiFileTypeUtils.isImage(null));
    }

}
