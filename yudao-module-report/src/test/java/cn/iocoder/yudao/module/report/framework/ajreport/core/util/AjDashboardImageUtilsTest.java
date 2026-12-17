package cn.iocoder.yudao.module.report.framework.ajreport.core.util;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AjDashboardImageUtils} 的单元测试类：只读取属于宿主文件服务的地址，内容经文件服务读取
 *
 * @author 芋道源码
 */
public class AjDashboardImageUtilsTest extends BaseMockitoUnitTest {

    private static final String URL = "http://files.test/a.png";
    private static final byte[] CONTENT = {1, 2, 3};

    @Mock
    private FileMapper fileMapper;
    @Mock
    private FileService fileService;

    /**
     * 工具类通过 SpringUtil 获取 FileMapper、FileService
     */
    private MockedStatic<SpringUtil> springUtilMock;

    @BeforeEach
    public void setUp() {
        springUtilMock = mockStatic(SpringUtil.class);
        springUtilMock.when(() -> SpringUtil.getBean(FileMapper.class)).thenReturn(fileMapper);
        springUtilMock.when(() -> SpringUtil.getBean(FileService.class)).thenReturn(fileService);
    }

    @AfterEach
    public void tearDown() {
        springUtilMock.close();
    }

    private static FileDO file(Long configId, String path, Long size) {
        return new FileDO().setConfigId(configId).setName("a.png").setPath(path).setUrl(URL).setSize(size);
    }

    private void mockFile(Long size) throws Exception {
        when(fileMapper.selectList(anyFunction(), eq(URL))).thenReturn(Collections.singletonList(file(7L, "2026/a.png", size)));
        lenient().when(fileService.getFileContent(7L, "2026/a.png")).thenReturn(CONTENT);
    }

    @SuppressWarnings("unchecked")
    private static SFunction<FileDO, ?> anyFunction() {
        return any(SFunction.class);
    }

    @Test
    public void testRead_hostFile() throws Exception {
        // mock 方法：文件服务中有该地址的记录，大小 3 字节
        mockFile(3L);

        // 调用：读取到文件内容
        byte[] result = AjDashboardImageUtils.read(URL, 1024);
        // 恰好等于上限也可以读取
        byte[] result2 = AjDashboardImageUtils.read(URL, CONTENT.length);
        // 断言
        assertArrayEquals(CONTENT, result);
        assertArrayEquals(CONTENT, result2);
    }

    @Test
    public void testRead_queryStringAndAnchorStripped() throws Exception {
        // mock 方法：文件服务中有该地址的记录
        mockFile(3L);

        // 调用：首尾空格、查询串、锚点被去掉后仍能命中
        byte[] result = AjDashboardImageUtils.read(" " + URL + "?X-Amz-Signature=abc#frag ", 1024);
        // 锚点在查询串之前：从锚点处截断
        byte[] result2 = AjDashboardImageUtils.read(URL + "#frag?X-Amz-Signature=abc", 1024);
        // 断言
        assertArrayEquals(CONTENT, result);
        assertArrayEquals(CONTENT, result2);
    }

    @Test
    public void testRead_sameUrlMultipleRecords_usesLatest() throws Exception {
        // mock 方法：同一地址有两条记录（id 1 较旧、id 2 较新）
        when(fileMapper.selectList(anyFunction(), eq(URL))).thenReturn(Arrays.asList(
                file(1L, "old/a.png", 3L), file(2L, "new/a.png", 3L)));
        when(fileService.getFileContent(2L, "new/a.png")).thenReturn(CONTENT);

        // 调用：读取的是最新一条记录的内容
        byte[] result = AjDashboardImageUtils.read(URL, 1024);
        // 断言
        assertArrayEquals(CONTENT, result);
        // 断言：旧记录的内容从未被读取
        verify(fileService, never()).getFileContent(eq(1L), any());
    }

    @Test
    public void testRead_notHostFile_neverReads() throws Exception {
        // 文件服务没有记录的地址（含内网地址、其他域名）：不读取，也不发起任何请求
        // 各种非宿主文件地址（含空串、null）均返回 null
        for (String url : new String[]{"http://169.254.169.254/latest/meta-data", "http://evil.example/x.png",
                "file:///etc/passwd", "image/abc", "", "  ", null}) {
            assertNull(AjDashboardImageUtils.read(url, 1024), String.valueOf(url));
        }
        // 断言：从未读取任何文件内容
        verify(fileService, never()).getFileContent(any(), any());
    }

    @Test
    public void testRead_tooLongUrl_noQuery() throws Exception {
        // 准备参数：地址长度超过上限
        String url = "http://files.test/" + String.join("", Collections.nCopies(1024, "a"));

        // 调用：返回 null
        byte[] result = AjDashboardImageUtils.read(url, 1024);
        // 断言
        assertNull(result);
        // 断言：不查询文件表，也不读取文件内容
        verifyNoInteractions(fileMapper, fileService);
    }

    @Test
    public void testRead_tooLarge() throws Exception {
        // 记录的大小超限：不读取
        mockFile(2048L);
        assertNull(AjDashboardImageUtils.read(URL, 1024));
        verify(fileService, never()).getFileContent(any(), any());
        // 记录没有大小、实际内容超限：读取后丢弃
        mockFile(null);
        assertNull(AjDashboardImageUtils.read(URL, CONTENT.length - 1));
    }

    @Test
    public void testRead_readFailureKeepsAddress() throws Exception {
        // mock 方法：记录存在，但读取文件内容时抛异常
        mockFile(3L);
        when(fileService.getFileContent(7L, "2026/a.png")).thenThrow(new IllegalStateException("存储不可用"));

        // 调用：读取失败时返回 null，不向外抛异常
        byte[] result = AjDashboardImageUtils.read(URL, 1024);
        // 断言
        assertNull(result);
    }

}
