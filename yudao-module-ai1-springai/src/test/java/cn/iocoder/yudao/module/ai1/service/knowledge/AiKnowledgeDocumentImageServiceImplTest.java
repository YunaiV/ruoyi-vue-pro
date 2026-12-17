package cn.iocoder.yudao.module.ai1.service.knowledge;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentImageMapper;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrException;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrResult;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeImageChunkRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeDocumentImageServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(AiKnowledgeDocumentImageServiceImpl.class)
public class AiKnowledgeDocumentImageServiceImplTest extends BaseDbUnitTest {

    private static final Long KNOWLEDGE_ID = 1L;
    private static final Long DOCUMENT_ID = 10L;

    @Resource
    private AiKnowledgeDocumentImageServiceImpl imageService;
    @Resource
    private AiKnowledgeDocumentImageMapper imageMapper;

    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private YudaoAiProperties aiProperties;

    private YudaoAiProperties.Knowledge knowledgeProperties;
    private final AtomicInteger uploadSeq = new AtomicInteger();
    private byte[] pngBytes;

    @BeforeEach
    public void setUp() throws Exception {
        knowledgeProperties = new YudaoAiProperties.Knowledge();
        when(aiProperties.getKnowledge()).thenReturn(knowledgeProperties);
        when(fileApi.createFile(any(byte[].class), anyString(), isNull(), anyString()))
                .thenAnswer(invocation -> "http://files/" + uploadSeq.incrementAndGet() + ".png");
        pngBytes = png(64, 64);
    }

    private static byte[] png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    private AiKnowledgeDO knowledge() {
        return new AiKnowledgeDO().setId(KNOWLEDGE_ID);
    }

    private AiKnowledgeDocumentDO document() {
        return new AiKnowledgeDocumentDO().setId(DOCUMENT_ID).setKnowledgeId(KNOWLEDGE_ID);
    }

    private AiKnowledgeDocumentParseRespBO.Image parsed(int sort) {
        return new AiKnowledgeDocumentParseRespBO.Image().setBytes(pngBytes).setMimeType("image/png").setSort(sort).setPageNo(sort);
    }

    // ========== saveImages ==========

    @Test
    public void testSaveImages_success() {
        AiKnowledgeDocumentParseRespBO.Image first = parsed(2).setCaption("图 5 合格证列表").setFigureNo("图 5")
                .setFigureTitle("合格证列表").setSectionTitle("2.3 证照管理");
        AiKnowledgeDocumentParseRespBO.Image second = parsed(1);

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(first, second));

        // 按解析顺序（sort）重新从 1 编号入库
        assertEquals(2, result.size());
        assertEquals(1, result.get(0).getSort());
        assertEquals(1, result.get(0).getPageNo());
        assertEquals(2, result.get(1).getSort());
        AiKnowledgeDocumentImageDO stored = imageMapper.selectById(result.get(1).getId());
        assertEquals(KNOWLEDGE_ID, stored.getKnowledgeId());
        assertEquals(DOCUMENT_ID, stored.getDocumentId());
        assertEquals("图 5 合格证列表", stored.getCaption());
        assertEquals("图 5", stored.getFigureNo());
        assertEquals("合格证列表", stored.getFigureTitle());
        assertEquals("2.3 证照管理", stored.getSectionTitle());
        assertTrue(stored.getUrl().startsWith("http://files/"));
        assertNull(stored.getChunkId());
        verify(fileApi, times(2)).createFile(any(byte[].class), anyString(), isNull(), eq("image/png"));
        assertEquals(2, imageService.getKnowledgeDocumentImageCountByDocumentId(DOCUMENT_ID));
    }

    @Test
    public void testSaveImages_respectsMaxCount() {
        knowledgeProperties.getImage().setMaxCount(2);

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(),
                Arrays.asList(parsed(1), parsed(2), parsed(3)));

        assertEquals(2, result.size());
        verify(fileApi, times(2)).createFile(any(byte[].class), anyString(), isNull(), anyString());
    }

    @Test
    public void testSaveImages_skipsOversizedAndNonImage() {
        knowledgeProperties.getImage().setMaxBytes((long) pngBytes.length); // 恰好等于上限的允许
        AiKnowledgeDocumentParseRespBO.Image big = new AiKnowledgeDocumentParseRespBO.Image().setBytes(new byte[pngBytes.length + 1]).setMimeType("image/png");
        AiKnowledgeDocumentParseRespBO.Image notImage = new AiKnowledgeDocumentParseRespBO.Image().setBytes("not an image at all".getBytes())
                .setMimeType("application/pdf");

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(),
                Arrays.asList(big, notImage, parsed(1)));

        assertEquals(1, result.size());
        verify(fileApi, times(1)).createFile(any(byte[].class), anyString(), isNull(), anyString());
    }

    @Test
    public void testSaveImages_externalUrl_downloadedAndArchived() {
        // 外链图片：下载后按真实内容判断类型并归档；不是图片、下载失败、没有地址的跳过
        AiKnowledgeDocumentParseRespBO.Image http = new AiKnowledgeDocumentParseRespBO.Image().setUrl("https://cdn.example.com/a.png");
        AiKnowledgeDocumentParseRespBO.Image notImage = new AiKnowledgeDocumentParseRespBO.Image().setUrl("https://cdn.example.com/b.png")
                .setMimeType("image/png");
        AiKnowledgeDocumentParseRespBO.Image failed = new AiKnowledgeDocumentParseRespBO.Image().setUrl("https://cdn.example.com/fail.png");
        AiKnowledgeDocumentParseRespBO.Image empty = new AiKnowledgeDocumentParseRespBO.Image();

        List<AiKnowledgeDocumentImageDO> result;
        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class)) {
            httpUtil.when(() -> HttpUtil.downloadBytes("https://cdn.example.com/a.png")).thenReturn(pngBytes);
            httpUtil.when(() -> HttpUtil.downloadBytes("https://cdn.example.com/b.png")).thenReturn("not an image at all".getBytes());
            httpUtil.when(() -> HttpUtil.downloadBytes("https://cdn.example.com/fail.png")).thenThrow(new RuntimeException("下载失败"));

            result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(http, notImage, failed, empty));
        }

        assertEquals(1, result.size());
        assertTrue(result.get(0).getUrl().startsWith("http://files/")); // 登记归档后的地址，不是原始外链
        verify(fileApi, times(1)).createFile(eq(pngBytes), anyString(), isNull(), eq("image/png"));
    }

    @Test
    public void testSaveImages_uploadFailure_skipsThatImage() {
        when(fileApi.createFile(any(byte[].class), anyString(), isNull(), anyString()))
                .thenThrow(new IllegalStateException("storage down")).thenReturn("http://files/ok.png");

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(),
                Arrays.asList(parsed(1), parsed(2)));

        assertEquals(1, result.size());
        assertEquals("http://files/ok.png", result.get(0).getUrl());
        assertEquals(1, result.get(0).getSort()); // 编号连续
    }

    @Test
    public void testSaveImages_replacesOldImages() {
        imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(parsed(1), parsed(2)));
        List<AiKnowledgeDocumentImageDO> old = imageService.getKnowledgeDocumentImageListByDocumentId(DOCUMENT_ID);
        assertEquals(2, old.size());

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(knowledge(), document(),
                Collections.singletonList(parsed(1)));

        assertEquals(1, result.size());
        assertEquals(1, imageMapper.selectListByDocumentId(DOCUMENT_ID).size());
        for (AiKnowledgeDocumentImageDO image : old) {
            assertNull(imageMapper.selectById(image.getId()));
        }
    }

    @Test
    public void testSaveImages_imageExtractDisabled_onlyCleans() {
        imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Collections.singletonList(parsed(1)));
        AiKnowledgeDO disabled = knowledge().setParseConfig(new AiKnowledgeDO.ParseConfig().setImageExtractEnabled(false));

        List<AiKnowledgeDocumentImageDO> result = imageService.saveKnowledgeDocumentImageList(disabled, document(), Collections.singletonList(parsed(1)));

        assertTrue(result.isEmpty());
        assertEquals(0, imageService.getKnowledgeDocumentImageCountByDocumentId(DOCUMENT_ID));
    }

    @Test
    public void testSaveImages_nullImages_onlyCleans() {
        imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Collections.singletonList(parsed(1)));

        assertTrue(imageService.saveKnowledgeDocumentImageList(knowledge(), document(), null).isEmpty());
        assertEquals(0, imageService.getKnowledgeDocumentImageCountByDocumentId(DOCUMENT_ID));
    }

    // ========== buildImageChunks / OCR ==========

    @Test
    public void testBuildImageChunks_captionOnly_whenOcrDisabled() {
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(
                parsed(1).setCaption("图 5 合格证列表").setFigureNo("图 5").setFigureTitle("合格证列表").setSectionTitle("2.3 证照管理"),
                parsed(2))); // 第二张既无图注也无章节：没有可检索文字

        List<AiKnowledgeImageChunkRespBO> chunks = imageService.buildKnowledgeDocumentImageChunkList(knowledge(), images);

        assertEquals(1, chunks.size());
        assertEquals(images.get(0).getId(), chunks.get(0).getImageId());
        assertEquals("图 5 合格证列表\n章节：2.3 证照管理", chunks.get(0).getContent());
        verifyNoInteractions(modelService); // imageOcrEnabled 默认 false，不取 OCR 模型
    }

    @Test
    public void testBuildImageChunks_withOcr_writesBackOcrText() {
        when(modelService.getOcrModel(88L)).thenReturn(prompt -> new OcrResponse(new OcrResult(" 合格证编号 A-001 ")));
        AiKnowledgeDO knowledge = knowledge().setOcrModelId(88L)
                .setParseConfig(new AiKnowledgeDO.ParseConfig().setImageOcrEnabled(true));
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge, document(), Arrays.asList(
                parsed(1).setCaption("图 5 合格证列表"), parsed(2)));

        List<AiKnowledgeImageChunkRespBO> chunks;
        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class)) {
            httpUtil.when(() -> HttpUtil.downloadBytes(anyString())).thenReturn(pngBytes);
            chunks = imageService.buildKnowledgeDocumentImageChunkList(knowledge, images);
        }

        assertEquals(2, chunks.size());
        assertEquals("图 5 合格证列表\n合格证编号 A-001", chunks.get(0).getContent());
        assertEquals("合格证编号 A-001", chunks.get(1).getContent()); // 无图注，仅 OCR 文本
        // 写回数据库
        assertEquals("合格证编号 A-001", imageMapper.selectById(images.get(0).getId()).getOcrText());
        assertEquals("合格证编号 A-001", imageMapper.selectById(images.get(1).getId()).getOcrText());
    }

    @Test
    public void testBuildImageChunks_ocrAlreadyDone_notRepeated() {
        OcrModel ocrModel = mock(OcrModel.class);
        when(modelService.getOcrModel(88L)).thenReturn(ocrModel);
        AiKnowledgeDO knowledge = knowledge().setOcrModelId(88L)
                .setParseConfig(new AiKnowledgeDO.ParseConfig().setImageOcrEnabled(true));
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge, document(), Collections.singletonList(parsed(1)));
        images.get(0).setOcrText("已有文字");

        List<AiKnowledgeImageChunkRespBO> chunks = imageService.buildKnowledgeDocumentImageChunkList(knowledge, images);

        assertEquals("已有文字", chunks.get(0).getContent());
        verifyNoInteractions(ocrModel);
    }

    @Test
    public void testBuildImageChunks_ocrFailure_fallsBackToCaption_andOtherImagesContinue() {
        AtomicInteger calls = new AtomicInteger();
        when(modelService.getOcrModel(88L)).thenReturn(prompt -> {
            if (calls.incrementAndGet() == 1) {
                throw new OcrException("TongYi", OcrException.Type.UPSTREAM_ERROR, "upstream error");
            }
            return new OcrResponse(new OcrResult("第二张的文字"));
        });
        AiKnowledgeDO knowledge = knowledge().setOcrModelId(88L)
                .setParseConfig(new AiKnowledgeDO.ParseConfig().setImageOcrEnabled(true));
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge, document(), Arrays.asList(
                parsed(1).setCaption("图 1 总览"), parsed(2).setCaption("图 2 细节")));

        List<AiKnowledgeImageChunkRespBO> chunks;
        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class)) {
            httpUtil.when(() -> HttpUtil.downloadBytes(anyString())).thenReturn(pngBytes);
            chunks = imageService.buildKnowledgeDocumentImageChunkList(knowledge, images);
        }

        assertEquals(2, chunks.size());
        assertEquals("图 1 总览", chunks.get(0).getContent()); // 失败：只用图注
        assertEquals("图 2 细节\n第二张的文字", chunks.get(1).getContent());
        assertNull(imageMapper.selectById(images.get(0).getId()).getOcrText(), "失败的不写回，可重试");
    }

    @Test
    public void testBuildImageChunks_ocrModelUnavailable_usesCaptionOnly() {
        when(modelService.getOcrModel(88L)).thenThrow(new IllegalStateException("model disabled"));
        AiKnowledgeDO knowledge = knowledge().setOcrModelId(88L)
                .setParseConfig(new AiKnowledgeDO.ParseConfig().setImageOcrEnabled(true));
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge, document(),
                Collections.singletonList(parsed(1).setCaption("图 1 总览")));

        List<AiKnowledgeImageChunkRespBO> chunks = imageService.buildKnowledgeDocumentImageChunkList(knowledge, images);

        assertEquals(1, chunks.size());
        assertEquals("图 1 总览", chunks.get(0).getContent());
    }

    @Test
    public void testBuildChunkContent_dedupAndLimit() {
        // OCR 文本已包含在图注里：不重复
        assertEquals("图 5 合格证列表", AiKnowledgeDocumentImageServiceImpl.buildChunkContent(
                new AiKnowledgeDocumentImageDO().setCaption("图 5 合格证列表").setOcrText("合格证列表")));
        // 没有图注：用图号 + 图题
        assertEquals("图 5 合格证列表", AiKnowledgeDocumentImageServiceImpl.buildChunkContent(
                new AiKnowledgeDocumentImageDO().setFigureNo("图 5").setFigureTitle("合格证列表")));
        // 空
        assertEquals("", AiKnowledgeDocumentImageServiceImpl.buildChunkContent(new AiKnowledgeDocumentImageDO()));
        // 长度受限
        String longOcr = StrUtil.repeat("字", 5000);
        assertEquals(AiKnowledgeDocumentImageServiceImpl.IMAGE_CHUNK_MAX_LENGTH,
                AiKnowledgeDocumentImageServiceImpl.buildChunkContent(new AiKnowledgeDocumentImageDO().setOcrText(longOcr)).length());
    }

    // ========== 关联、删除、查询 ==========

    @Test
    public void testBindAndClearChunk() {
        List<AiKnowledgeDocumentImageDO> images = imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(parsed(1), parsed(2)));

        imageService.updateKnowledgeDocumentImageChunkId(images.get(0).getId(), 500L);
        imageService.updateKnowledgeDocumentImageChunkId(images.get(1).getId(), 501L);

        assertEquals(500L, imageMapper.selectById(images.get(0).getId()).getChunkId());
        List<AiKnowledgeDocumentImageDO> byChunks = imageService.getKnowledgeDocumentImageListByChunkIds(Arrays.asList(500L, 501L, 999L));
        assertEquals(2, byChunks.size());
        assertTrue(imageService.getKnowledgeDocumentImageListByChunkIds(Collections.emptyList()).isEmpty());

        imageService.updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(Collections.singletonList(500L));

        assertNull(imageMapper.selectById(images.get(0).getId()).getChunkId());
        assertEquals(501L, imageMapper.selectById(images.get(1).getId()).getChunkId());
        assertNotNull(imageMapper.selectById(images.get(0).getId()), "派生分段被删除时图片保留");
    }

    @Test
    public void testDeleteKnowledgeDocumentImageListByDocumentId_andKnowledgeId() {
        imageService.saveKnowledgeDocumentImageList(knowledge(), document(), Arrays.asList(parsed(1), parsed(2)));
        AiKnowledgeDocumentDO other = new AiKnowledgeDocumentDO().setId(11L).setKnowledgeId(KNOWLEDGE_ID);
        imageService.saveKnowledgeDocumentImageList(knowledge(), other, Collections.singletonList(parsed(1)));

        imageService.deleteKnowledgeDocumentImageListByDocumentId(DOCUMENT_ID);

        assertEquals(0, imageService.getKnowledgeDocumentImageCountByDocumentId(DOCUMENT_ID));
        assertEquals(1, imageService.getKnowledgeDocumentImageCountByDocumentId(11L));

        imageService.deleteKnowledgeDocumentImageListByKnowledgeId(KNOWLEDGE_ID);

        assertEquals(0, imageService.getKnowledgeDocumentImageCountByDocumentId(11L));
    }

}
