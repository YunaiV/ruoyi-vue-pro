package cn.iocoder.yudao.module.report.framework.ureport2.core.provider;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ureport2.vo.UReport2FileSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ureport2.UReport2FileDO;
import cn.iocoder.yudao.module.report.framework.ureport2.core.cache.UReport2ReportDefinitionCache;
import cn.iocoder.yudao.module.report.service.ureport2.UReport2FileService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.util.StreamUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.UREPORT2_FILE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@link UReport2DatabaseReportProvider} 的单元测试类
 *
 * @author 芋道源码
 */
public class UReport2DatabaseReportProviderTest extends BaseMockitoUnitTest {

    @InjectMocks
    private UReport2DatabaseReportProvider provider;

    @Mock
    private UReport2FileService ureport2FileService;
    @Mock
    private UReport2ReportDefinitionCache reportDefinitionCache;

    @Test
    public void testLoadReport_success() throws Exception {
        // mock 方法：按去掉存储前缀的名称查询
        String content = "<ureport>销售报表</ureport>";
        when(ureport2FileService.getFileByName(eq("demo.ureport.xml")))
                .thenReturn(new UReport2FileDO().setName("demo.ureport.xml").setContent(content));

        // 调用
        InputStream inputStream = provider.loadReport("db:demo.ureport.xml");
        // 断言
        assertEquals(content, StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8));
    }

    @Test
    public void testLoadReport_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> provider.loadReport("db:demo.ureport.xml"), UREPORT2_FILE_NOT_EXISTS);
        // 断言
        verify(ureport2FileService).getFileByName(eq("demo.ureport.xml"));
    }

    @Test
    public void testDeleteReport() {
        // 调用
        provider.deleteReport("db:demo.ureport.xml");
        // 断言：按去掉存储前缀的名称删除
        verify(ureport2FileService).deleteFileByName(eq("demo.ureport.xml"));
    }

    @Test
    public void testSaveReport() {
        // mock 方法
        when(ureport2FileService.saveFile(any())).thenReturn("v1");

        // 调用
        provider.saveReport("db:demo.ureport.xml", "<ureport/>");
        // 断言：按去掉存储前缀的名称保存
        ArgumentCaptor<UReport2FileSaveReqVO> saveReqVOCaptor = ArgumentCaptor.forClass(UReport2FileSaveReqVO.class);
        verify(ureport2FileService).saveFile(saveReqVOCaptor.capture());
        assertEquals("demo.ureport.xml", saveReqVOCaptor.getValue().getName());
        assertEquals("<ureport/>", saveReqVOCaptor.getValue().getContent());
        // 断言：使用包含存储前缀的名称，与本次发布的版本号，通知模板缓存
        verify(reportDefinitionCache).onFileSaved(eq("db:demo.ureport.xml"), eq("v1"));
    }

    @Test
    public void testGetPrefix() {
        assertEquals("db:", provider.getPrefix());
    }

}
