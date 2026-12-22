package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDashboardImageUtils} 的单元测试类：只读取属于宿主文件服务的地址，内容经文件服务读取
 *
 * 按地址查找登记记录、同名取最后一条、大小上限和读取存储失败的处理由 FileServiceImplTest 覆盖
 *
 * @author 芋道源码
 */
public class AjDashboardImageUtilsTest extends BaseMockitoUnitTest {

    private static final String URL = "http://files.test/a.png";
    private static final byte[] CONTENT = {1, 2, 3};

    @Mock
    private FileApi fileApi;

    /**
     * 工具类通过 SpringUtil 获取 FileApi
     */
    private MockedStatic<SpringUtil> springUtilMock;

    @BeforeEach
    public void setUp() {
        springUtilMock = mockStatic(SpringUtil.class);
        springUtilMock.when(() -> SpringUtil.getBean(FileApi.class)).thenReturn(fileApi);
    }

    @AfterEach
    public void tearDown() {
        springUtilMock.close();
    }

    @Test
    public void testRead_hostFile() {
        // mock 方法：文件服务按已登记的地址读取到内容
        when(fileApi.getFileContentByUrl(URL, 1024)).thenReturn(CONTENT);
        when(fileApi.getFileContentByUrl(URL, CONTENT.length)).thenReturn(CONTENT);

        // 调用
        byte[] result = AjDashboardImageUtils.read(URL, 1024);
        byte[] result2 = AjDashboardImageUtils.read(URL, CONTENT.length);
        // 断言：大小上限原样交给文件服务
        assertArrayEquals(CONTENT, result);
        assertArrayEquals(CONTENT, result2);
    }

    @Test
    public void testRead_queryStringAndAnchorStripped() {
        // mock 方法：文件服务按已登记的地址读取到内容
        when(fileApi.getFileContentByUrl(URL, 1024)).thenReturn(CONTENT);

        // 调用：首尾空格、查询串、锚点被去掉后仍能命中
        byte[] result = AjDashboardImageUtils.read(" " + URL + "?X-Amz-Signature=abc#frag ", 1024);
        // 锚点在查询串之前：从锚点处截断
        byte[] result2 = AjDashboardImageUtils.read(URL + "#frag?X-Amz-Signature=abc", 1024);
        // 断言
        assertArrayEquals(CONTENT, result);
        assertArrayEquals(CONTENT, result2);
    }

    @Test
    public void testRead_notHostFile_neverReads() {
        // 调用，并断言：非宿主文件地址（含内网地址、其他域名、空串、null）均返回 null
        for (String url : new String[]{"http://169.254.169.254/latest/meta-data", "http://evil.example/x.png",
                "file:///etc/passwd", "image/abc", "", "  ", null}) {
            assertNull(AjDashboardImageUtils.read(url, 1024), String.valueOf(url));
        }
        // 断言：空串、空白、null 不查询文件服务，其余 4 个地址都只按登记记录查找
        verify(fileApi, times(4)).getFileContentByUrl(any(), eq(1024L));
    }

    @Test
    public void testRead_tooLongUrl_noQuery() {
        // 准备参数：地址长度超过上限
        String url = "http://files.test/" + String.join("", Collections.nCopies(1024, "a"));

        // 调用
        byte[] result = AjDashboardImageUtils.read(url, 1024);
        // 断言：返回 null，且不查询文件服务
        assertNull(result);
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testRead_queryFailure_throws() {
        // mock 方法：文件服务查询文件记录失败
        IllegalStateException exception = new IllegalStateException("查询文件记录失败");
        when(fileApi.getFileContentByUrl(URL, 1024)).thenThrow(exception);

        // 调用，并断言异常：查库异常继续上抛，不被吞成 null
        assertSame(exception, assertThrows(IllegalStateException.class, () -> AjDashboardImageUtils.read(URL, 1024)));
    }

}
