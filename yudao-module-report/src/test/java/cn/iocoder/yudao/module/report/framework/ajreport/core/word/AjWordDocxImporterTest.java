package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_WORD_IMPORT_FAILED;
import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjWordDocxImporter} 的单元测试：导入 POI 现场生成的 docx、yudao-univer 实际导出的 docx、手写的边界 docx，
 * 检查快照与清单；再写回 docx 检查往返
 *
 * @author 芋道源码
 */
public class AjWordDocxImporterTest {

    @Test
    public void testRead_supportedElementsAndWarnings() throws Exception {
        // 准备参数
        byte[] docx = buildDocx();
        writeSample("import-fixture.docx", docx);

        // 调用
        AjWordDocxImporter.Result result = AjWordDocxImporter.read(docx, "导入样例");
        JSONObject snapshot = result.getSnapshot();
        writeSample("import-fixture.json", snapshot.toJSONString());
        // 断言：清单只有嵌套表格、页码域
        assertEquals(Arrays.asList("NESTED_TABLE_FLATTENED", "UNSUPPORTED_FIELD"),
                result.getWarnings().stream().map(AjWordDocxImporter.Warning::getCode).sorted().collect(Collectors.toList()));
        // 断言：正文文字；软换行拆成两段；嵌套表格的内容展开到外层单元格
        JSONObject body = snapshot.getJSONObject("body");
        String stream = body.getString("dataStream");
        assertTrue(stream.startsWith("年度销售报告\r粗体红字斜体下划线\t芋道链接\r换行后的文字\r第一项\r第二项\r\u001A"), stream);
        assertTrue(stream.contains("\u001C华东\r嵌套内容\r\r\n\u001D"), stream);
        assertTrue(stream.endsWith("\r\n"), stream);
        assertEquals("导入样例", snapshot.getString("title"));
        // 断言：段落格式：标题 1、居中；首行缩进 21 磅、段后 12 磅，软换行拆成两段：首行缩进只在第一段、段后距只在最后一段
        JSONObject titleStyle = paragraphAt(body, stream.indexOf('\r')).getJSONObject("paragraphStyle");
        assertEquals(4, titleStyle.getIntValue("namedStyleType"));
        assertEquals(2, titleStyle.getIntValue("horizontalAlign"));
        JSONObject textStyle = paragraphAt(body, stream.indexOf("\r换行")).getJSONObject("paragraphStyle");
        assertEquals(21, textStyle.getJSONObject("indentFirstLine").getDoubleValue("v"), 0.001);
        assertFalse(textStyle.containsKey("spaceBelow"));
        JSONObject continuedStyle = paragraphAt(body, stream.indexOf("\r第一项")).getJSONObject("paragraphStyle");
        assertFalse(continuedStyle.containsKey("indentFirstLine"));
        assertEquals(12, continuedStyle.getJSONObject("spaceBelow").getDoubleValue("v"), 0.001);
        // 断言：文字格式：样式继承（标题 16 磅加粗）、直接格式（粗体、红色、宋体、14 磅；斜体、下划线）
        assertEquals(16, styleAt(body, 0).getDoubleValue("fs"), 0.001);
        assertEquals(1, styleAt(body, 0).getIntValue("bl"));
        JSONObject boldRed = styleAt(body, stream.indexOf("粗体"));
        assertEquals(1, boldRed.getIntValue("bl"));
        assertEquals("#C00000", boldRed.getJSONObject("cl").getString("rgb"));
        assertEquals("宋体", boldRed.getString("eastAsiaFontFamily"));
        assertEquals(14, boldRed.getDoubleValue("fs"), 0.001);
        JSONObject italic = styleAt(body, stream.indexOf("斜体"));
        assertEquals(1, italic.getIntValue("it"));
        assertEquals(1, italic.getJSONObject("ul").getIntValue("s"));
        // 断言：超链接
        JSONObject link = body.getJSONArray("customRanges").getJSONObject(0);
        assertEquals(0, link.getIntValue("rangeType"));
        assertEquals("https://www.iocoder.cn", link.getJSONObject("properties").getString("url"));
        assertEquals("芋道链接", stream.substring(link.getIntValue("startIndex"), link.getIntValue("endIndex") + 1));
        // 断言：列表：项目符号，同一列表
        JSONObject bullet1 = paragraphAt(body, stream.indexOf("第一项") + 3).getJSONObject("bullet");
        JSONObject bullet2 = paragraphAt(body, stream.indexOf("第二项") + 3).getJSONObject("bullet");
        assertEquals("BULLET_LIST", bullet1.getString("listType"));
        assertEquals(bullet1.getString("listId"), bullet2.getString("listId"));
        // 断言：表格：3 行 3 列网格；首行跨两列（被覆盖的格 columnSpan 为 0）、重复表头、底纹；第 3 列跨两行（续格 rowSpan 为 0）
        JSONObject table = snapshot.getJSONObject("tableSource").values().stream().map(o -> (JSONObject) o).findFirst().get();
        JSONArray rows = table.getJSONArray("tableRows");
        assertEquals(3, rows.size());
        assertEquals(Arrays.asList("2/1", "0/1", "1/1"), spans(rows.getJSONObject(0)));
        assertEquals(Arrays.asList("1/1", "1/1", "1/2"), spans(rows.getJSONObject(1)));
        assertEquals(Arrays.asList("1/1", "1/1", "1/0"), spans(rows.getJSONObject(2)));
        assertEquals(1, rows.getJSONObject(0).getIntValue("repeatHeaderRow"));
        assertEquals("#D9E1F2", rows.getJSONObject(0).getJSONArray("tableCells").getJSONObject(0)
                .getJSONObject("backgroundColor").getString("rgb"));
        assertEquals(Arrays.asList(100.0, 150.0, 125.0), table.getJSONArray("tableColumns").stream()
                .map(c -> ((JSONObject) c).getJSONObject("size").getJSONObject("width").getDouble("v")).collect(Collectors.toList()));
        // 断言：图片：嵌入、40×30 磅
        JSONObject drawing = (JSONObject) snapshot.getJSONObject("drawings").values().iterator().next();
        assertTrue(drawing.getString("source").startsWith("data:image/png;base64,"));
        assertEquals(40, drawing.getJSONObject("docTransform").getJSONObject("size").getDoubleValue("width"), 0.01);
        assertEquals(30, drawing.getJSONObject("docTransform").getJSONObject("size").getDoubleValue("height"), 0.01);
        assertEquals(drawing.getString("drawingId"), body.getJSONArray("customBlocks").getJSONObject(0).getString("blockId"));
        // 断言：页眉页脚（页码域按显示的文字）；页面：A4 横向、页边距 72 磅
        JSONObject style = snapshot.getJSONObject("documentStyle");
        assertEquals("页眉文字\r\n", storyStream(snapshot, "headers", style.getString("defaultHeaderId")));
        assertEquals("第 1 页\r\n", storyStream(snapshot, "footers", style.getString("defaultFooterId")));
        assertEquals(841.9, style.getJSONObject("pageSize").getDoubleValue("width"), 0.01);
        assertEquals(595.3, style.getJSONObject("pageSize").getDoubleValue("height"), 0.01);
        assertEquals(1, style.getIntValue("pageOrient"));
        assertEquals(72, style.getDoubleValue("marginLeft"), 0.01);
    }

    @Test
    public void testRead_thenWrite_roundTrip() throws Exception {
        // 调用：导入后再写回 docx
        JSONObject snapshot = AjWordDocxImporter.read(buildDocx(), null).getSnapshot();
        byte[] docx = AjWordDocxWriter.write(snapshot, null);
        writeSample("import-roundtrip.docx", docx);
        // 断言：用 POI 打开，合并、表头、底纹、图片、超链接、列表、页眉页脚、横向纸张都还在
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            XWPFTable table = document.getTables().get(0);
            assertTrue(table.getRow(0).isRepeatHeader());
            assertEquals(2, table.getRow(0).getTableCells().size());
            assertEquals(2, table.getRow(0).getCell(0).getCTTc().getTcPr().getGridSpan().getVal().intValue());
            assertEquals("D9E1F2", table.getRow(0).getCell(0).getColor());
            CTTcPr restart = table.getRow(1).getCell(2).getCTTc().getTcPr();
            CTTcPr cont = table.getRow(2).getCell(2).getCTTc().getTcPr();
            assertEquals(STMerge.RESTART, restart.getVMerge().getVal());
            assertTrue(cont.getVMerge().getVal() == null || cont.getVMerge().getVal() == STMerge.CONTINUE);
            assertEquals("合并 300", table.getRow(1).getCell(2).getText());
            // 制表符写在原来的位置（文字与制表符按顺序）
            assertEquals("粗体红字斜体下划线\t芋道链接", document.getParagraphs().get(1).getText());
            assertEquals(1, document.getAllPictures().size());
            assertEquals("https://www.iocoder.cn", document.getHyperlinks()[0].getURL());
            assertNotNull(document.getNumbering());
            assertEquals("页眉文字", document.getHeaderFooterPolicy().getDefaultHeader().getText().trim());
            assertEquals("第 1 页", document.getHeaderFooterPolicy().getDefaultFooter().getText().trim());
            assertEquals("landscape", document.getDocument().getBody().getSectPr().getPgSz().getOrient().toString());
        }
    }

    @Test
    public void testRead_univerReference_thenWrite() throws Exception {
        // 调用：yudao-univer 实际导出的 docx（没有 settings.xml）
        AjWordDocxImporter.Result result = AjWordDocxImporter.read(univerReferenceDocx(), "采购合同");
        JSONObject snapshot = result.getSnapshot();
        writeSample("univer-reference-import.json", snapshot.toJSONString());
        // 断言：正文、内容控件、表格（重复表头、最后一行跨两列）、分页符、图片、页眉页脚、页边距
        assertEquals(Collections.emptyList(), result.getWarnings());
        JSONObject body = snapshot.getJSONObject("body");
        String stream = body.getString("dataStream");
        assertTrue(stream.startsWith("采购合同\r合同号：HT-0001；客户：华东集团\r\u001A"), stream);
        assertTrue(stream.contains("\u000F\f附件：\b\r\n"), stream);
        JSONObject sdt = body.getJSONArray("customRanges").getJSONObject(0);
        assertEquals("header.customer", sdt.getJSONObject("properties").getString("tag"));
        assertEquals("华东集团", stream.substring(sdt.getIntValue("startIndex"), sdt.getIntValue("endIndex") + 1));
        JSONArray rows = snapshot.getJSONObject("tableSource").values().stream().map(o -> (JSONObject) o).findFirst().get()
                .getJSONArray("tableRows");
        assertEquals(4, rows.size());
        assertEquals(1, rows.getJSONObject(0).getIntValue("repeatHeaderRow"));
        assertEquals(Arrays.asList("2/1", "0/1", "1/1"), spans(rows.getJSONObject(3)));
        JSONObject drawing = (JSONObject) snapshot.getJSONObject("drawings").values().iterator().next();
        assertEquals(80, drawing.getJSONObject("docTransform").getJSONObject("size").getDoubleValue("width"), 0.01);
        JSONObject style = snapshot.getJSONObject("documentStyle");
        assertEquals("芋道合同页眉\r\n", storyStream(snapshot, "headers", style.getString("defaultHeaderId")));
        assertEquals("芋道合同页脚\r\n", storyStream(snapshot, "footers", style.getString("defaultFooterId")));
        assertEquals(64, style.getDoubleValue("marginLeft"), 0.01);
        assertEquals(56, style.getDoubleValue("marginTop"), 0.01);
        assertNull(style.get("evenAndOddHeaders"));

        // 调用：写回 docx
        byte[] docx = AjWordDocxWriter.write(snapshot, null);
        writeSample("univer-reference-roundtrip.docx", docx);
        // 断言：表格、图片、页眉页脚都在；表格默认边框每边只有一项，单元格边框按原文四边
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            XWPFTable table = document.getTables().get(0);
            assertEquals(4, table.getNumberOfRows());
            assertEquals("产品2", table.getRow(2).getCell(0).getText());
            assertEquals(1, document.getAllPictures().size());
            assertEquals(1, document.getHeaderList().size());
            assertEquals(1, document.getFooterList().size());
            String tblBorders = table.getCTTbl().getTblPr().getTblBorders().xmlText();
            for (String side : new String[]{"top", "left", "bottom", "right", "insideH", "insideV"}) {
                assertEquals(1, count(tblBorders, "<w:" + side + " "), tblBorders);
            }
            assertTrue(tblBorders.contains("CBD5E1"), tblBorders);
            String tcBorders = table.getRow(1).getCell(0).getCTTc().getTcPr().getTcBorders().xmlText();
            assertEquals(4, count(tcBorders, "w:color=\"CBD5E1\""), tcBorders);
        }
    }

    @Test
    public void testRead_edgeCases() throws Exception {
        // 调用：两节、分栏符、不安全的超链接、软分页、空内容控件、块级内容控件、包在 w:sdt 里且含嵌套表格的行（没有 settings.xml）
        AjWordDocxImporter.Result result = AjWordDocxImporter.read(edgeDocx(), null);
        JSONObject snapshot = result.getSnapshot();
        // 断言：清单如实列出不保留的部分
        Map<String, Integer> warnings = new LinkedHashMap<>();
        result.getWarnings().forEach(warning -> warnings.put(warning.getCode(), warning.getCount()));
        assertEquals(2, warnings.get("MULTI_SECTION_FLATTENED"));
        assertEquals(2, warnings.get("UNSUPPORTED_COLUMNS")); // 第一节的分栏符、第二节不带 num 的不等宽两栏
        assertEquals(1, warnings.get("UNSUPPORTED_HYPERLINK"));
        assertEquals(2, warnings.get("BLOCK_SDT_FLATTENED")); // 块级内容控件、包住表格行的控件各一处
        assertEquals(1, warnings.get("NESTED_TABLE_FLATTENED"));
        // 断言：页面、页眉取第一节
        JSONObject style = snapshot.getJSONObject("documentStyle");
        assertEquals(36, style.getDoubleValue("marginLeft"), 0.01);
        assertEquals(595.3, style.getJSONObject("pageSize").getDoubleValue("width"), 0.01);
        assertNull(style.get("pageOrient"));
        assertEquals("第一节页眉\r\n", storyStream(snapshot, "headers", style.getString("defaultHeaderId")));
        assertEquals(1, snapshot.getJSONObject("headers").size());
        // 断言：不安全的链接按普通文字；软分页不导入；空内容控件写占位提示；块级控件按内容
        JSONObject body = snapshot.getJSONObject("body");
        String stream = body.getString("dataStream");
        assertTrue(stream.startsWith("第一节危险链接软分页后【请输入空控件】\r块级内容\r\u001A"), stream);
        JSONArray ranges = body.getJSONArray("customRanges");
        assertEquals(1, ranges.size());
        assertEquals(2, ranges.getJSONObject(0).getIntValue("rangeType"));
        assertTrue(ranges.getJSONObject(0).getJSONObject("properties").getBooleanValue("showingPlaceholder"));
        // 断言：w:sdt 里的行属于外层表格，嵌套表格的行不提升到外层
        JSONObject table = snapshot.getJSONObject("tableSource").values().stream().map(o -> (JSONObject) o).findFirst().get();
        assertEquals(1, table.getJSONArray("tableRows").size());
        assertEquals(2, table.getJSONArray("tableRows").getJSONObject(0).getJSONArray("tableCells").size());
        assertTrue(stream.contains("\u001C内层\r\r\n\u001D"), stream);
        assertTrue(stream.endsWith("第二节\r\n"), stream);
    }

    @Test
    public void testRead_notDocx() throws Exception {
        // 准备参数：.doc（OLE2）
        ByteArrayOutputStream ole2 = new ByteArrayOutputStream();
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.writeFilesystem(ole2);
        }

        // 调用，并断言异常：.doc、加密文件、其他格式都给出明确原因
        assertServiceException(() -> AjWordDocxImporter.read(ole2.toByteArray(), null), AJ_WORD_IMPORT_FAILED,
                "不支持 .doc 或加密的 Word 文件，请在 Word 中另存为未加密的 .docx 后导入");
        assertServiceException(() -> AjWordDocxImporter.read("not a docx".getBytes(StandardCharsets.UTF_8), null),
                AJ_WORD_IMPORT_FAILED, "文件不是 .docx 格式");
    }

    /**
     * 段落结束符在 index 的段落定义，没有时断言失败
     */
    private static JSONObject paragraphAt(JSONObject body, int index) {
        for (Object item : body.getJSONArray("paragraphs")) {
            if (((JSONObject) item).getIntValue("startIndex") == index) {
                return (JSONObject) item;
            }
        }
        throw new AssertionError("位置 " + index + " 没有段落");
    }

    /**
     * 位置 index 上的文字样式（ts），没有样式时为空对象
     */
    private static JSONObject styleAt(JSONObject body, int index) {
        for (Object item : body.getJSONArray("textRuns")) {
            JSONObject run = (JSONObject) item;
            if (run.getIntValue("st") <= index && index < run.getIntValue("ed")) {
                return run.getJSONObject("ts");
            }
        }
        return new JSONObject();
    }

    /**
     * 每个单元格的「跨列/跨行」
     */
    private static List<String> spans(JSONObject row) {
        List<String> result = new ArrayList<>();
        for (Object cell : row.getJSONArray("tableCells")) {
            result.add(((JSONObject) cell).getIntValue("columnSpan") + "/" + ((JSONObject) cell).getIntValue("rowSpan"));
        }
        return result;
    }

    private static int count(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            count++;
        }
        return count;
    }

    /**
     * 页眉（headers）或页脚（footers）里编号为 id 的 dataStream
     */
    private static String storyStream(JSONObject snapshot, String key, String id) {
        return snapshot.getJSONObject(key).getJSONObject(id).getJSONObject("body").getString("dataStream");
    }

}
