package cn.iocoder.yudao.module.infra.framework.file.core.local;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClientConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_PATH_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link LocalFileClient} 的单元测试
 *
 * @author 芋道源码
 */
public class LocalFileClientTest {

    @TempDir
    public File tempDir;

    @Test
    public void testUpload_success() {
        // 准备参数
        LocalFileClient client = createClient();
        byte[] content = "test".getBytes(StandardCharsets.UTF_8);
        String path = "avatar/test.txt";

        // 调用：上传
        String url = client.upload(content, path, "text/plain");
        // 断言：上传
        assertEquals("http://127.0.0.1:48080/admin-api/infra/file/0/get/avatar/test.txt", url);
        assertArrayEquals(content, FileUtil.readBytes(new File(tempDir, path)));
        assertArrayEquals(content, client.getContent(path));

        // 调用：删除
        client.delete(path);
        // 断言：删除
        assertFalse(FileUtil.exist(new File(tempDir, path)));
    }

    @Test
    public void testUpload_encodeUrlPath() {
        // 准备参数
        LocalFileClient client = createClient();
        byte[] content = "test".getBytes(StandardCharsets.UTF_8);
        String path = "avatar/中文 100%+文件.txt";

        // 调用
        String url = client.upload(content, path, "text/plain");
        // 断言
        assertEquals("http://127.0.0.1:48080/admin-api/infra/file/0/get/avatar/%E4%B8%AD%E6%96%87%20100%25+%E6%96%87%E4%BB%B6.txt", url);
        assertArrayEquals(content, FileUtil.readBytes(new File(tempDir, path)));
    }

    @Test
    public void testUpload_stream() throws Exception {
        // 准备参数：3MB 的文件流
        LocalFileClient client = createClient();
        byte[] content = new byte[3 * 1024 * 1024];
        Arrays.fill(content, (byte) 'a');
        String path = "avatar/大文件.txt";

        // 调用
        String url = client.upload(new ByteArrayInputStream(content), content.length, path, "text/plain");
        // 断言：边读边写到目标文件，打开的文件流读取到完整内容
        assertEquals("http://127.0.0.1:48080/admin-api/infra/file/0/get/avatar/%E5%A4%A7%E6%96%87%E4%BB%B6.txt", url);
        assertArrayEquals(content, FileUtil.readBytes(new File(tempDir, path)));
        try (InputStream input = client.getStream(path)) {
            assertArrayEquals(content, IoUtil.readBytes(input, false));
        }
    }

    @Test
    public void testGetStream_notExists() {
        // 准备参数
        LocalFileClient client = createClient();

        // 调用，并断言：文件不存在时返回 null，沿用 404 规则；路径越界仍拒绝
        assertNull(client.getStream("avatar/missing.txt"));

        // 调用，并断言异常
        assertServiceException(() -> client.getStream("../test.txt"), FILE_PATH_INVALID);
    }

    @Test
    public void testUpload_pathInvalid() {
        // 准备参数
        LocalFileClient client = createClient();
        byte[] content = "test".getBytes(StandardCharsets.UTF_8);

        // 调用，并断言异常
        assertServiceException(() -> client.upload(content, "../test.txt", "text/plain"), FILE_PATH_INVALID);
        // 断言
        assertFalse(FileUtil.exist(new File(tempDir.getParentFile(), "test.txt")));
    }

    @Test
    public void testUpload_replaceBinary() {
        // 准备参数：两份非文本字节，第二份更短，用于核对覆盖后没有残留旧字节
        LocalFileClient client = createClient();
        byte[] oldContent = new byte[256];
        for (int i = 0; i < oldContent.length; i++) {
            oldContent[i] = (byte) i;
        }
        byte[] content = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x00, (byte) 0xFF, (byte) 0x80, 0x7F};
        String path = "image/test.png";

        // 调用：首次上传
        client.upload(oldContent, path, "image/png");
        // 断言：首次上传
        assertArrayEquals(oldContent, client.getContent(path));

        // 调用：同一路径再次上传
        String url = client.upload(content, path, "image/png");
        // 断言：整体替换为新内容，磁盘与读取结果一致
        assertEquals("http://127.0.0.1:48080/admin-api/infra/file/0/get/image/test.png", url);
        assertArrayEquals(content, FileUtil.readBytes(new File(tempDir, path)));
        assertArrayEquals(content, client.getContent(path));
    }

    @Test
    public void testGetContent_notFound() {
        // 准备参数
        LocalFileClient client = createClient();
        String path = "avatar/" + randomString() + ".txt";

        // 调用
        byte[] content = client.getContent(path);
        // 断言：文件不存在时返回 null，且不会创建文件
        assertNull(content);
        assertFalse(FileUtil.exist(new File(tempDir, path)));
    }

    private LocalFileClient createClient() {
        LocalFileClientConfig config = new LocalFileClientConfig();
        config.setDomain("http://127.0.0.1:48080");
        config.setBasePath(tempDir.getAbsolutePath());
        LocalFileClient client = new LocalFileClient(0L, config);
        client.init();
        return client;
    }

}
