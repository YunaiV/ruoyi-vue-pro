package cn.iocoder.yudao.framework.common.util.servlet;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IORuntimeException;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ServletUtils} 的单元测试类：输出文件时，响应头要在写内容之前设置
 *
 * @author 芋道源码
 */
public class ServletUtilsTest {

    private static final byte[] CONTENT = {1, 2, 3};

    @TempDir
    private File tempDir;

    @Test
    public void testWriteAttachment_defaultContentType() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();

        // 调用
        ServletUtils.writeAttachment(response, "凭证导入模板.xlsx", CONTENT);
        // 断言：写内容时，默认的内容类型、中文附件名、内容长度都已设置
        assertEquals("application/octet-stream", response.contentTypeOnWrite);
        assertEquals("attachment;filename=%E5%87%AD%E8%AF%81%E5%AF%BC%E5%85%A5%E6%A8%A1%E6%9D%BF.xlsx",
                response.contentDispositionOnWrite);
        assertEquals(CONTENT.length, response.contentLengthOnWrite);
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
    }

    @Test
    public void testWriteAttachment_contentType() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();

        // 调用
        ServletUtils.writeAttachment(response, "销售报表 2026.pdf", "application/pdf", CONTENT);
        // 断言：使用指定的内容类型，附件名按 UTF-8 编码（空格编码为 +）
        assertEquals("application/pdf", response.contentTypeOnWrite);
        assertEquals("attachment;filename=%E9%94%80%E5%94%AE%E6%8A%A5%E8%A1%A8+2026.pdf",
                response.contentDispositionOnWrite);
        assertEquals(CONTENT.length, response.contentLengthOnWrite);
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
    }

    @Test
    public void testWriteAttachment_file() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();
        File file = FileUtil.writeBytes(CONTENT, new File(tempDir, "keep.zip"));

        // 调用
        ServletUtils.writeAttachment(response, "答卷附件.zip", ContentTypeEnum.ZIP.getType(), file, false);
        // 断言：写内容时，内容类型、中文附件名、内容长度都已设置
        assertEquals(ContentTypeEnum.ZIP.getType(), response.contentTypeOnWrite);
        assertEquals("attachment;filename=%E7%AD%94%E5%8D%B7%E9%99%84%E4%BB%B6.zip", response.contentDispositionOnWrite);
        assertEquals(CONTENT.length, response.contentLengthOnWrite);
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
        // 断言：文件保留
        assertTrue(file.exists());
    }

    @Test
    public void testWriteAttachment_deleteFile() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();
        File file = FileUtil.writeBytes(CONTENT, new File(tempDir, "delete.zip"));

        // 调用
        ServletUtils.writeAttachment(response, "答卷附件.zip", ContentTypeEnum.ZIP.getType(), file, true);
        // 断言：内容完整输出，文件已删除
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
        assertFalse(file.exists());
    }

    @Test
    public void testWriteAttachment_deleteFileOnError() {
        // 准备参数：写出时连接已断开
        HttpServletResponseWrapper response = new HttpServletResponseWrapper(new MockHttpServletResponse()) {

            @Override
            public ServletOutputStream getOutputStream() {
                return new ServletOutputStream() {

                    @Override
                    public void write(int b) throws IOException {
                        throw new IOException("Broken pipe");
                    }

                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setWriteListener(WriteListener writeListener) {
                    }

                };
            }

        };
        File file = FileUtil.writeBytes(CONTENT, new File(tempDir, "error.zip"));

        // 调用，并断言异常
        assertThrows(IORuntimeException.class, () -> ServletUtils.writeAttachment(
                response, "答卷附件.zip", ContentTypeEnum.ZIP.getType(), file, true));
        // 断言：下载中断，文件也已删除
        assertFalse(file.exists());
    }

    @Test
    public void testGetAttachmentOutputStream() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();

        // 调用：分两次写出，模拟流式输出
        OutputStream out = ServletUtils.getAttachmentOutputStream(response, "工作空间.zip", "application/octet-stream");
        out.write(CONTENT, 0, 1);
        out.write(CONTENT, 1, CONTENT.length - 1);
        // 断言：写内容时，内容类型、中文附件名已设置；长度未知，不设置内容长度
        assertEquals("application/octet-stream", response.contentTypeOnWrite);
        assertEquals("attachment;filename=%E5%B7%A5%E4%BD%9C%E7%A9%BA%E9%97%B4.zip", response.contentDispositionOnWrite);
        assertNull(response.contentLengthOnWrite);
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
    }

    @Test
    public void testWriteInline() throws IOException {
        // 准备参数
        RecordingResponse response = new RecordingResponse();

        // 调用
        ServletUtils.writeInline(response, "打印预览.pdf", "application/pdf", CONTENT);
        // 断言：Content-Disposition 为 inline，浏览器直接打开
        assertEquals("application/pdf", response.contentTypeOnWrite);
        assertEquals("inline;filename=%E6%89%93%E5%8D%B0%E9%A2%84%E8%A7%88.pdf", response.contentDispositionOnWrite);
        assertEquals(CONTENT.length, response.contentLengthOnWrite);
        assertArrayEquals(CONTENT, response.mock.getContentAsByteArray());
    }

    /**
     * 第一次写内容时，记录当时已设置的响应头
     */
    private static class RecordingResponse extends HttpServletResponseWrapper {

        private final MockHttpServletResponse mock;

        private boolean written;
        private String contentTypeOnWrite;
        private String contentDispositionOnWrite;
        private Integer contentLengthOnWrite;

        private RecordingResponse() {
            this(new MockHttpServletResponse());
        }

        private RecordingResponse(MockHttpServletResponse mock) {
            super(mock);
            this.mock = mock;
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            ServletOutputStream delegate = mock.getOutputStream();
            return new ServletOutputStream() {

                @Override
                public void write(int b) throws IOException {
                    recordHeaders();
                    delegate.write(b);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    recordHeaders();
                    delegate.write(b, off, len);
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setWriteListener(WriteListener writeListener) {
                }

            };
        }

        private void recordHeaders() {
            if (written) {
                return;
            }
            written = true;
            contentTypeOnWrite = mock.getContentType();
            contentDispositionOnWrite = mock.getHeader("Content-Disposition");
            contentLengthOnWrite = mock.getHeader("Content-Length") == null ? null : mock.getContentLength();
        }

    }

}
