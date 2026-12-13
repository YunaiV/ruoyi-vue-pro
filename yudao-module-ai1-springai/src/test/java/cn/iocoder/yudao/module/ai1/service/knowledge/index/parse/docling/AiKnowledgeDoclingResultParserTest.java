package cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeDoclingResultParser} 的单元测试
 *
 * @author 芋道源码
 */
public class AiKnowledgeDoclingResultParserTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    private static String dataUri() {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(PNG);
    }

    /**
     * 构造一份 DoclingDocument：章节 2.3 下有一张带图注的图，章节 2.4 下有一张无图注的图，另有一张 body 未引用的图和一张占位图
     */
    private static String resultJson() {
        String json = String.format("{\n"
                + "  \"name\": \"manual\", \"schema_name\": \"DoclingDocument\", \"version\": \"1.7.0\",\n"
                + "  \"origin\": {\"mimetype\": \"application/pdf\", \"filename\": \"manual.pdf\"},\n"
                + "  \"body\": {\"children\": [\n"
                + "    {\"$ref\": \"#/texts/0\"}, {\"$ref\": \"#/groups/0\"}, {\"$ref\": \"#/texts/3\"}, {\"$ref\": \"#/pictures/1\"}\n"
                + "  ]},\n"
                + "  \"groups\": [{\"children\": [{\"$ref\": \"#/pictures/0\"}, {\"$ref\": \"#/texts/2\"}]}],\n"
                + "  \"texts\": [\n"
                + "    {\"label\": \"section_header\", \"text\": \"2.3 证照管理\"},\n"
                + "    {\"label\": \"text\", \"text\": \"正文\"},\n"
                + "    {\"label\": \"caption\", \"text\": \"图 5 合格证列表\"},\n"
                + "    {\"label\": \"section_header\", \"text\": \"2.4 其他\"}\n"
                + "  ],\n"
                + "  \"tables\": [{\"label\": \"table\"}],\n"
                + "  \"pictures\": [\n"
                + "    {\"image\": {\"uri\": \"%s\", \"mimetype\": \"image/png\"}, \"captions\": [{\"$ref\": \"#/texts/2\"}],\n"
                + "     \"prov\": [{\"page_no\": 3}]},\n"
                + "    {\"image\": {\"uri\": \"%s\"}, \"captions\": [], \"prov\": [{\"page_no\": 4}]},\n"
                + "    {\"image\": {\"uri\": \"%s\"}, \"captions\": []},\n"
                + "    {\"image\": {\"uri\": \"placeholder\"}, \"captions\": []}\n"
                + "  ],\n"
                + "  \"pages\": {\"1\": {}, \"2\": {}, \"3\": {}, \"4\": {}}\n"
                + "}\n", dataUri(), dataUri(), dataUri());
        String md = "# 手册\\n\\n![Image](" + dataUri() + ")\\n\\n<!-- image -->\\n\\n\\n\\n正文";
        return "{\"status\":\"success\",\"processing_time\":1.5,\"document\":{\"filename\":\"manual.pdf\","
                + "\"md_content\":\"" + md + "\",\"json_content\":" + json + "}}";
    }

    @Test
    public void testParse_contentMetadataAndCounts() {
        AiKnowledgeDocumentParseRespBO result = AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(resultJson()));

        // Markdown：base64 图片和占位注释被移除，空行折叠
        assertEquals("# 手册\n\n正文", result.getMdContent());
        assertEquals("# 手册\n\n正文", result.getContent());
        assertEquals(4, result.getPageCount());
        assertEquals(1, result.getTableCount());
        assertEquals(4 + 1 + 4, result.getElementCount()); // texts + tables + pictures
        assertEquals("success", result.getEngineMetadata().get("status"));
        assertEquals("manual.pdf", result.getEngineMetadata().get("filename"));
        assertEquals("application/pdf", result.getEngineMetadata().get("mimetype"));
        assertEquals(1.5, result.getEngineMetadata().get("processingTime"));
    }

    @Test
    public void testParse_imagesInReadingOrder_withCaptionPageAndSection() {
        AiKnowledgeDocumentParseRespBO result = AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(resultJson()));

        // 占位图被跳过：共 3 张，阅读顺序为 pictures/0（章节 2.3）、pictures/1（章节 2.4）、未被 body 引用的 pictures/2
        assertEquals(3, result.getImages().size());
        AiKnowledgeDocumentParseRespBO.Image first = result.getImages().get(0);
        assertArrayEquals(PNG, first.getBytes());
        assertEquals("image/png", first.getMimeType());
        assertEquals(3, first.getPageNo());
        assertEquals("图 5 合格证列表", first.getCaption());
        assertEquals("图 5", first.getFigureNo());
        assertEquals("合格证列表", first.getFigureTitle());
        assertEquals("2.3 证照管理", first.getSectionTitle());
        assertEquals(1, first.getSort());

        AiKnowledgeDocumentParseRespBO.Image second = result.getImages().get(1);
        assertEquals(4, second.getPageNo());
        assertNull(second.getCaption());
        assertEquals("2.4 其他", second.getSectionTitle());
        assertEquals(2, second.getSort());

        AiKnowledgeDocumentParseRespBO.Image third = result.getImages().get(2);
        assertNull(third.getSectionTitle());
        assertNull(third.getPageNo());
        assertEquals(3, third.getSort());
    }

    @Test
    public void testParse_jsonContentAsString_andNoImages() {
        String json = "{\"texts\":[{\"label\":\"text\",\"text\":\"a\"}],\"tables\":[],\"pictures\":[],\"pages\":{\"1\":{}}}";
        String result = "{\"status\":\"success\",\"document\":{\"md_content\":\"hi\",\"json_content\":"
                + JsonUtils.toJsonString(json) + "}}";

        AiKnowledgeDocumentParseRespBO bo = AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(result));

        assertEquals("hi", bo.getContent());
        assertEquals(1, bo.getPageCount());
        assertEquals(0, bo.getTableCount());
        assertTrue(bo.getImages().isEmpty());
    }

    @Test
    public void testParse_withoutJsonContent() {
        AiKnowledgeDocumentParseRespBO bo = AiKnowledgeDoclingResultParser.parse(
                JsonUtils.parseTree("{\"status\":\"success\",\"document\":{\"md_content\":\"only md\"}}"));

        assertEquals("only md", bo.getMdContent());
        assertNull(bo.getPageCount());
        assertNull(bo.getElementCount());
        assertTrue(bo.getImages().isEmpty());
    }

    @Test
    public void testParse_selfAndCyclicGroupReferences_doNotLoopForever() {
        // 构造 groups/0 引用自己、groups/1 与 groups/2 互相引用，图片仍能按顺序取到且只取一次
        String json = String.format("{\n"
                + "  \"body\": {\"children\": [{\"$ref\": \"#/groups/0\"}, {\"$ref\": \"#/groups/1\"}]},\n"
                + "  \"groups\": [\n"
                + "    {\"children\": [{\"$ref\": \"#/groups/0\"}, {\"$ref\": \"#/pictures/0\"}]},\n"
                + "    {\"children\": [{\"$ref\": \"#/groups/2\"}]},\n"
                + "    {\"children\": [{\"$ref\": \"#/groups/1\"}, {\"$ref\": \"#/pictures/1\"}]}\n"
                + "  ],\n"
                + "  \"texts\": [], \"tables\": [],\n"
                + "  \"pictures\": [\n"
                + "    {\"image\": {\"uri\": \"%s\"}}, {\"image\": {\"uri\": \"%s\"}}\n"
                + "  ]\n"
                + "}\n", dataUri(), dataUri());

        AiKnowledgeDocumentParseRespBO bo = assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
                AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(
                        "{\"document\":{\"md_content\":\"x\",\"json_content\":" + json + "}}")));

        assertEquals(2, bo.getImages().size());
    }

    @Test
    public void testParse_deeplyNestedGroups_stopAtDepthLimit() {
        // 150 层嵌套（超过深度上限 64）：不抛栈溢出，且仍能通过“未被 body 引用的图片补在最后”拿到图片
        StringBuilder groups = new StringBuilder();
        for (int i = 0; i < 150; i++) {
            groups.append(i > 0 ? "," : "").append("{\"children\": [{\"$ref\": \"#/groups/").append(i + 1).append("\"}]}");
        }
        groups.append(",{\"children\": [{\"$ref\": \"#/pictures/0\"}]}");
        String json = "{\"body\": {\"children\": [{\"$ref\": \"#/groups/0\"}]}, \"groups\": [" + groups
                + "], \"texts\": [], \"tables\": [], \"pictures\": [{\"image\": {\"uri\": \"" + dataUri() + "\"}}]}";

        AiKnowledgeDocumentParseRespBO bo = AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(
                "{\"document\":{\"md_content\":\"x\",\"json_content\":" + json + "}}"));

        assertEquals(1, bo.getImages().size());
    }

    // ========== docling-serve 1.21：图元不带图片，按 prov 从页面图裁剪 ==========

    /**
     * 生成页面图：白底，指定像素区域填充指定颜色
     */
    private static String pageDataUri(int width, int height, Color color, int x, int y, int w, int h) throws IOException {
        BufferedImage page = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = page.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(color);
        g.fillRect(x, y, w, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(page, "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private static BufferedImage readImage(byte[] bytes) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    private static AiKnowledgeDocumentParseRespBO parseJsonContent(String json, String md) {
        return AiKnowledgeDoclingResultParser.parse(JsonUtils.parseTree(
                "{\"status\":\"success\",\"document\":{\"md_content\":\"" + md + "\",\"json_content\":" + json + "}}"));
    }

    @Test
    public void testParse_embeddedPageImages_cropByProvBbox() throws IOException {
        // 准备参数：与 docling-serve 1.21 embedded 模式一致，pictures[*].image 为 null，pages[*].image 为内嵌页面图
        // 页面 100x50pt，页面图 200x100px（2 倍）
        // 第 1 页：BOTTOMLEFT bbox l=10,t=40,r=30,b=20 → 像素 (20,20) 起 40x40，红色
        // 第 2 页：TOPLEFT bbox l=50,t=5,r=90,b=15 → 像素 (100,10) 起 80x20，蓝色
        String page1 = pageDataUri(200, 100, Color.RED, 20, 20, 40, 40);
        String page2 = pageDataUri(200, 100, Color.BLUE, 100, 10, 80, 20);
        String json = String.format("{\n"
                + "  \"body\": {\"children\": [\n"
                + "    {\"$ref\": \"#/texts/0\"}, {\"$ref\": \"#/pictures/0\"}, {\"$ref\": \"#/texts/1\"},\n"
                + "    {\"$ref\": \"#/texts/2\"}, {\"$ref\": \"#/pictures/1\"}\n"
                + "  ]},\n"
                + "  \"texts\": [\n"
                + "    {\"label\": \"section_header\", \"text\": \"2.3 证照管理\"},\n"
                + "    {\"label\": \"caption\", \"text\": \"图 5 合格证列表\"},\n"
                + "    {\"label\": \"section_header\", \"text\": \"2.4 其他\"}\n"
                + "  ],\n"
                + "  \"tables\": [],\n"
                + "  \"pictures\": [\n"
                + "    {\"image\": null, \"captions\": [{\"$ref\": \"#/texts/1\"}],\n"
                + "     \"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 10, \"t\": 40, \"r\": 30, \"b\": 20, \"coord_origin\": \"BOTTOMLEFT\"}}]},\n"
                + "    {\"image\": null, \"captions\": [],\n"
                + "     \"prov\": [{\"page_no\": 2, \"bbox\": {\"l\": 50, \"t\": 5, \"r\": 90, \"b\": 15, \"coord_origin\": \"TOPLEFT\"}}]}\n"
                + "  ],\n"
                + "  \"pages\": {\n"
                + "    \"1\": {\"page_no\": 1, \"size\": {\"width\": 100, \"height\": 50},\n"
                + "          \"image\": {\"mimetype\": \"image/png\", \"dpi\": 144, \"size\": {\"width\": 200, \"height\": 100}, \"uri\": \"%s\"}},\n"
                + "    \"2\": {\"page_no\": 2, \"size\": {\"width\": 100, \"height\": 50},\n"
                + "          \"image\": {\"mimetype\": \"image/png\", \"dpi\": 144, \"size\": {\"width\": 200, \"height\": 100}, \"uri\": \"%s\"}}\n"
                + "  }\n"
                + "}\n", page1, page2);
        String md = "# 手册\\n\\n![Image](" + page1 + ")\\n\\n正文";

        // 调用
        AiKnowledgeDocumentParseRespBO result = parseJsonContent(json, md);

        // 断言：Markdown 仍移除 base64 图片
        assertEquals("# 手册\n\n正文", result.getMdContent());
        // 断言：按阅读顺序裁出 2 张，元数据保留
        assertEquals(2, result.getImages().size());
        AiKnowledgeDocumentParseRespBO.Image first = result.getImages().get(0);
        assertEquals("image/png", first.getMimeType());
        assertNull(first.getUrl());
        assertEquals(1, first.getPageNo());
        assertEquals("图 5 合格证列表", first.getCaption());
        assertEquals("图 5", first.getFigureNo());
        assertEquals("合格证列表", first.getFigureTitle());
        assertEquals("2.3 证照管理", first.getSectionTitle());
        assertEquals(1, first.getSort());
        BufferedImage firstImage = readImage(first.getBytes());
        assertEquals(40, firstImage.getWidth());
        assertEquals(40, firstImage.getHeight());
        assertEquals(Color.RED.getRGB(), firstImage.getRGB(0, 0));
        assertEquals(Color.RED.getRGB(), firstImage.getRGB(39, 39));

        AiKnowledgeDocumentParseRespBO.Image second = result.getImages().get(1);
        assertEquals(2, second.getPageNo());
        assertNull(second.getCaption());
        assertEquals("2.4 其他", second.getSectionTitle());
        assertEquals(2, second.getSort());
        BufferedImage secondImage = readImage(second.getBytes());
        assertEquals(80, secondImage.getWidth());
        assertEquals(20, secondImage.getHeight());
        assertEquals(Color.BLUE.getRGB(), secondImage.getRGB(0, 0));
        assertEquals(Color.BLUE.getRGB(), secondImage.getRGB(79, 19));
    }

    @Test
    public void testParse_samePageMultiplePictures_eachCropByOwnBbox() throws IOException {
        // 准备参数：同一页两张图，body 中先引用下方的图；各自按自己的 bbox 裁剪，与 Markdown 顺序无关
        BufferedImage page = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = page.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 200, 50); // 上半页红
        g.setColor(Color.BLUE);
        g.fillRect(0, 50, 200, 50); // 下半页蓝
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(page, "png", out);
        String pageUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        String json = String.format("{\n"
                + "  \"body\": {\"children\": [{\"$ref\": \"#/pictures/1\"}, {\"$ref\": \"#/pictures/0\"}]},\n"
                + "  \"texts\": [], \"tables\": [],\n"
                + "  \"pictures\": [\n"
                + "    {\"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 25, \"coord_origin\": \"BOTTOMLEFT\"}}]},\n"
                + "    {\"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 25, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]}\n"
                + "  ],\n"
                + "  \"pages\": {\"1\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"%s\"}}}\n"
                + "}\n", pageUri);

        // 调用
        AiKnowledgeDocumentParseRespBO result = parseJsonContent(json, "x");

        // 断言：第一张为 pictures/1（下半页蓝），第二张为 pictures/0（上半页红）；page.image.size 缺失时按页面图实际像素换算
        assertEquals(2, result.getImages().size());
        BufferedImage first = readImage(result.getImages().get(0).getBytes());
        assertEquals(200, first.getWidth());
        assertEquals(50, first.getHeight());
        assertEquals(Color.BLUE.getRGB(), first.getRGB(100, 25));
        BufferedImage second = readImage(result.getImages().get(1).getBytes());
        assertEquals(Color.RED.getRGB(), second.getRGB(100, 25));
    }

    @Test
    public void testParse_pictureDataUriPreferredOverPageImage() throws IOException {
        // 准备参数：图元自带 data URI，同时页面图存在
        String json = String.format("{\n"
                + "  \"body\": {\"children\": [{\"$ref\": \"#/pictures/0\"}]},\n"
                + "  \"texts\": [], \"tables\": [],\n"
                + "  \"pictures\": [{\"image\": {\"uri\": \"%s\", \"mimetype\": \"image/png\"},\n"
                + "    \"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]}],\n"
                + "  \"pages\": {\"1\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"%s\"}}}\n"
                + "}\n", dataUri(), pageDataUri(200, 100, Color.RED, 0, 0, 1, 1));

        // 调用
        AiKnowledgeDocumentParseRespBO result = parseJsonContent(json, "x");

        // 断言：直接使用图元自带的图片，不裁剪
        assertEquals(1, result.getImages().size());
        assertArrayEquals(PNG, result.getImages().get(0).getBytes());
    }

    @Test
    public void testParse_placeholderAndReferencedWithoutPageImage_noImages() {
        // 准备参数：占位模式（图元、页面都无图）与引用模式的相对文件名（页面无图），均无法取到图片
        String json = "{\n"
                + "  \"body\": {\"children\": [{\"$ref\": \"#/pictures/0\"}, {\"$ref\": \"#/pictures/1\"}]},\n"
                + "  \"texts\": [], \"tables\": [],\n"
                + "  \"pictures\": [\n"
                + "    {\"image\": null,\n"
                + "     \"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]},\n"
                + "    {\"image\": {\"uri\": \"image_000000_abc.png\", \"mimetype\": \"image/png\"},\n"
                + "     \"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]}\n"
                + "  ],\n"
                + "  \"pages\": {\"1\": {\"size\": {\"width\": 100, \"height\": 50}}}\n"
                + "}\n";

        // 调用
        AiKnowledgeDocumentParseRespBO result = parseJsonContent(json, "# 手册\\n\\n<!-- image -->\\n\\n正文");

        // 断言
        assertTrue(result.getImages().isEmpty());
        assertEquals("# 手册\n\n正文", result.getMdContent());
    }

    @Test
    public void testParse_invalidPageImageOrBbox_skipped() throws IOException {
        // 准备参数：第 1 页页面图损坏；第 2 页 bbox 完全在页面外；第 3 页缺少 bbox；第 4 页正常
        String json = String.format("{\n"
                + "  \"body\": {\"children\": [\n"
                + "    {\"$ref\": \"#/pictures/0\"}, {\"$ref\": \"#/pictures/1\"}, {\"$ref\": \"#/pictures/2\"}, {\"$ref\": \"#/pictures/3\"}\n"
                + "  ]},\n"
                + "  \"texts\": [], \"tables\": [],\n"
                + "  \"pictures\": [\n"
                + "    {\"prov\": [{\"page_no\": 1, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]},\n"
                + "    {\"prov\": [{\"page_no\": 2, \"bbox\": {\"l\": 200, \"t\": 50, \"r\": 300, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]},\n"
                + "    {\"prov\": [{\"page_no\": 3}]},\n"
                + "    {\"prov\": [{\"page_no\": 4, \"bbox\": {\"l\": 0, \"t\": 50, \"r\": 100, \"b\": 0, \"coord_origin\": \"BOTTOMLEFT\"}}]}\n"
                + "  ],\n"
                + "  \"pages\": {\n"
                + "    \"1\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"data:image/png;base64,bm90LWEtcG5n\"}},\n"
                + "    \"2\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"%1$s\"}},\n"
                + "    \"3\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"%1$s\"}},\n"
                + "    \"4\": {\"size\": {\"width\": 100, \"height\": 50}, \"image\": {\"uri\": \"%1$s\"}}\n"
                + "  }\n"
                + "}\n", pageDataUri(200, 100, Color.RED, 0, 0, 200, 100));

        // 调用
        AiKnowledgeDocumentParseRespBO result = parseJsonContent(json, "x");

        // 断言：只保留第 4 页的整页裁剪，sort 连续
        assertEquals(1, result.getImages().size());
        assertEquals(4, result.getImages().get(0).getPageNo());
        assertEquals(1, result.getImages().get(0).getSort());
        assertEquals(200, readImage(result.getImages().get(0).getBytes()).getWidth());
    }

    @Test
    public void testSplitCaption() {
        assertArrayEquals(new String[]{"图 5", "合格证列表"}, AiKnowledgeDoclingResultParser.splitCaption("图 5 合格证列表"));
        assertArrayEquals(new String[]{"图5", "合格证列表"}, AiKnowledgeDoclingResultParser.splitCaption("图5：合格证列表"));
        assertArrayEquals(new String[]{"Figure 2-1", "System overview"},
                AiKnowledgeDoclingResultParser.splitCaption("Figure 2-1. System overview"));
        assertArrayEquals(new String[]{"图 3", null}, AiKnowledgeDoclingResultParser.splitCaption("图 3"));
        assertArrayEquals(new String[]{null, null}, AiKnowledgeDoclingResultParser.splitCaption("系统架构示意"));
        assertArrayEquals(new String[]{null, null}, AiKnowledgeDoclingResultParser.splitCaption(null));
    }

}
