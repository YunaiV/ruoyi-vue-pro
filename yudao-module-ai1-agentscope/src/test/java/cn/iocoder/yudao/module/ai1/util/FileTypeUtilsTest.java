package cn.iocoder.yudao.module.ai1.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FileTypeUtils} 的单元测试：按内容、按文件名识别，无法识别时的默认值，是否图片
 *
 * @author 芋道源码
 */
public class FileTypeUtilsTest {

    @Test
    public void testGetMineType_data() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R'};
        assertEquals("image/png", FileTypeUtils.getMineType(png));
        assertEquals("application/pdf", FileTypeUtils.getMineType("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("application/octet-stream", FileTypeUtils.getMineType(new byte[]{0x00, 0x01, 0x02, (byte) 0xFE}));
    }

    @Test
    public void testGetMineType_name() {
        assertEquals("audio/mpeg", FileTypeUtils.getMineType("song.mp3"));
        assertEquals("image/jpeg", FileTypeUtils.getMineType("https://a.com/b/photo.JPG"));
        assertEquals("application/octet-stream", FileTypeUtils.getMineType("unknown.zzz-not-a-type"));
    }

    @Test
    public void testIsImage() {
        assertTrue(FileTypeUtils.isImage("image/webp"));
        assertFalse(FileTypeUtils.isImage("application/pdf"));
        assertFalse(FileTypeUtils.isImage(null));
    }

}
