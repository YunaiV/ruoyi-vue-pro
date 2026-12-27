package cn.iocoder.yudao.module.lms.util;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    public void testBuildAttachmentList_success() {
        // 调用
        List<LmsCourseDO.Attachment> result = LmsAttachmentUtils.buildAttachmentList(Collections.singletonList(buildReqVO(URL, "讲义.docx")));
        // 断言：全部取提交值，扩展名取自文件名
        assertEquals(1, result.size());
        LmsCourseDO.Attachment attachment = result.get(0);
        assertEquals("讲义.docx", attachment.getName());
        assertEquals(2048L, attachment.getFileSize());
        assertEquals("docx", attachment.getExtension());
        assertEquals(URL, attachment.getUrl());
    }

    @Test
    public void testBuildAttachmentList_nameBlank() {
        // 准备参数：编码后的中文名、带签名参数，以及带有未编码 % 的文件名
        String encodedUrl = "http://files.test/20261226/%E8%AE%B2%E4%B9%89.pdf?sign=a/b.png";
        String percentUrl = "http://files.test/20261226/进度100%.pdf";

        // 调用
        List<LmsCourseDO.Attachment> result = LmsAttachmentUtils.buildAttachmentList(
                Arrays.asList(buildReqVO(encodedUrl, ""), buildReqVO(percentUrl, null)));
        // 断言：文件名从访问地址中解析，访问地址保持原值
        assertEquals("讲义.pdf", result.get(0).getName());
        assertEquals("pdf", result.get(0).getExtension());
        assertEquals(encodedUrl, result.get(0).getUrl());
        assertEquals("进度100%.pdf", result.get(1).getName());
    }

    @Test
    public void testBuildAttachmentList_nameWithoutExtension() {
        // 调用
        List<LmsCourseDO.Attachment> result = LmsAttachmentUtils.buildAttachmentList(Collections.singletonList(buildReqVO(URL + "?sign=1", "讲义")));
        // 断言：文件名取提交值，扩展名从访问地址中解析
        assertEquals("讲义", result.get(0).getName());
        assertEquals("pdf", result.get(0).getExtension());
    }

    @Test
    public void testBuildAttachmentList_empty() {
        // 调用，并断言
        assertTrue(LmsAttachmentUtils.buildAttachmentList(null).isEmpty());
        assertTrue(LmsAttachmentUtils.buildAttachmentList(Collections.emptyList()).isEmpty());
    }

    @Test
    public void testPresignUrl_blank() {
        // 调用，并断言：没有地址时，不签发
        assertNull(LmsAttachmentUtils.presignUrl(fileApi, null));
        assertEquals("", LmsAttachmentUtils.presignUrl(fileApi, ""));
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testBuildPresignedAttachmentList() {
        // 准备参数
        List<LmsCourseDO.Attachment> attachments = LmsAttachmentUtils.buildAttachmentList(Collections.singletonList(buildReqVO(URL, null)));
        // mock 方法
        when(fileApi.presignGetUrlQuietly(eq(URL), eq(7200))).thenReturn(URL + "?sign=1");

        // 调用
        List<LmsFileRespVO> result = LmsAttachmentUtils.buildPresignedAttachmentList(fileApi, attachments);
        // 断言：返回短期访问地址，原附件的地址不变
        assertEquals(1, result.size());
        assertEquals("a.pdf", result.get(0).getName());
        assertEquals(URL + "?sign=1", result.get(0).getUrl());
        assertEquals(URL, attachments.get(0).getUrl());
    }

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

    private static LmsFileSaveReqVO buildReqVO(String url, String name) {
        LmsFileSaveReqVO reqVO = new LmsFileSaveReqVO();
        reqVO.setUrl(url);
        reqVO.setName(name);
        reqVO.setFileSize(2048L);
        return reqVO;
    }

}
