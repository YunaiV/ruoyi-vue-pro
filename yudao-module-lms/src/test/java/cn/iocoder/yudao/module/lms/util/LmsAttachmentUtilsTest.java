package cn.iocoder.yudao.module.lms.util;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link LmsAttachmentUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class LmsAttachmentUtilsTest extends BaseMockitoUnitTest {

    private static final String URL = "http://files.test/20261226/a.pdf";

    @Mock
    private FileApi fileApi;

    @Test
    public void testGetFileContent_blank() {
        // 调用，并断言：没有地址时，不读取
        assertNull(LmsAttachmentUtils.getFileContent(fileApi, null));
        assertNull(LmsAttachmentUtils.getFileContent(fileApi, ""));
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testGetFileContent_hit() {
        // mock 方法
        String url = URL + "?sign=1";
        when(fileApi.getFileContentByUrl(eq(url), anyLong())).thenReturn(new byte[]{1});

        // 调用，并断言：原地址命中时，不再重复读取
        assertArrayEquals(new byte[]{1}, LmsAttachmentUtils.getFileContent(fileApi, url));
        verify(fileApi, never()).getFileContentByUrl(eq(URL), anyLong());
    }

    @Test
    public void testGetFileContent_fallback() {
        // mock 方法：只有去掉查询参数的地址可以读取
        String url = URL + "?sign=1";
        when(fileApi.getFileContentByUrl(eq(url), anyLong())).thenReturn(null);
        when(fileApi.getFileContentByUrl(eq(URL), anyLong())).thenReturn(new byte[]{1});

        // 调用，并断言
        assertArrayEquals(new byte[]{1}, LmsAttachmentUtils.getFileContent(fileApi, url));
    }

}
