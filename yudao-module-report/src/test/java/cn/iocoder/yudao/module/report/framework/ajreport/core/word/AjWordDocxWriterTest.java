package cn.iocoder.yudao.module.report.framework.ajreport.core.word;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSdtRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.report.framework.ajreport.core.word.AjWordTestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjWordDocxWriter} 的单元测试：写出填好数据的快照，再用 POI 打开检查内容
 *
 * @author 芋道源码
 */
public class AjWordDocxWriterTest {

    @Test
    public void testWrite_filledTemplate() throws Exception {
        // 准备参数：填好 3 行明细的快照
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(salesRows()));

        // 调用
        byte[] docx = AjWordDocxWriter.write(snapshot, null);
        writeSample("filled-many.docx", docx);

        // 断言：用 POI 打开
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            // 段落：标题为标题 1、居中、加粗；占位符已替换；SDT 写成 w:sdt，保留别名、绑定路径
            List<XWPFParagraph> paragraphs = document.getParagraphs();
            XWPFParagraph title = paragraphs.get(0);
            assertEquals("销售报告 2024", title.getText());
            assertEquals("Heading1", title.getStyle());
            assertEquals(ParagraphAlignment.CENTER, title.getAlignment());
            assertTrue(title.getRuns().get(0).isBold());
            assertEquals("负责人：王经理，地区：华东", paragraphs.get(1).getText());
            CTSdtRun sdt = paragraphs.get(2).getCTP().getSdtArray(0);
            assertEquals("销售总额", sdt.getSdtPr().getAlias().getVal());
            assertEquals("summary.total", sdt.getSdtPr().getDataBinding().getXpath());
            assertEquals("销售总额：600 元", paragraphs.get(2).getText().replace("\n", ""));
            // 表格：表头 + 3 行明细 + 合计；表头跨页重复，明细保留姓名列的红色
            XWPFTable table = document.getTables().get(0);
            assertEquals(5, table.getRows().size());
            assertTrue(table.getRow(0).isRepeatHeader());
            assertFalse(table.getRow(1).isRepeatHeader());
            assertEquals(java.util.Arrays.asList("序号", "姓名", "金额"), texts(table.getRow(0)));
            assertEquals(java.util.Arrays.asList("2", "李四", "200"), texts(table.getRow(2)));
            assertEquals(java.util.Arrays.asList("合计", "", "600"), texts(table.getRow(4)));
            assertEquals("C00000", table.getRow(3).getCell(1).getParagraphs().get(0).getRuns().get(0).getColor());
            assertEquals("D9E1F2", table.getRow(0).getCell(0).getColor());
            // 页眉：已填数
            assertEquals("页眉 华东 销售报告", document.getHeaderFooterPolicy().getDefaultHeader().getText().trim());
            // 页面：A4 纵向
            CTSectPr sectPr = document.getDocument().getBody().getSectPr();
            assertEquals(11906, ((Number) sectPr.getPgSz().getW()).intValue());
            assertEquals(16838, ((Number) sectPr.getPgSz().getH()).intValue());
        }
    }

    @Test
    public void testWrite_inlineControlsSoftBreaksAndLinks() throws Exception {
        // 准备参数：同一样式段里的制表符、软分页（renderedPageBreaks 记录的 \f）、硬分页；不安全的链接、文档内书签；日期控件
        // 位置：甲0 \t1 乙2 \f3 丙4 \f5 丁6 \r7 坏8 链9 书10 签11 \r12 日13 期14 \r15 \n16
        String stream = "甲\t乙\f丙\f丁\r坏链书签\r日期\r\n";
        JSONObject body = new JSONObject();
        body.put("dataStream", stream);
        body.put("textRuns", JSON.parseArray("[{\"st\":0,\"ed\":7,\"ts\":{\"bl\":1}}]"));
        body.put("paragraphs", JSON.parseArray("[{\"startIndex\":7},{\"startIndex\":12},{\"startIndex\":15}]"));
        body.put("sectionBreaks", JSON.parseArray("[{\"startIndex\":16}]"));
        body.put("renderedPageBreaks", JSON.parseArray("[3]"));
        body.put("customRanges", JSON.parseArray("[{\"rangeId\":\"l1\",\"rangeType\":0,\"startIndex\":8,\"endIndex\":9,"
                + "\"properties\":{\"url\":\"javascript:alert(1)\"}},{\"rangeId\":\"l2\",\"rangeType\":0,\"startIndex\":10,"
                + "\"endIndex\":11,\"properties\":{\"url\":\"#bm\"}},{\"rangeId\":\"d1\",\"rangeType\":2,\"startIndex\":13,"
                + "\"endIndex\":14,\"properties\":{\"kind\":\"date\",\"alias\":\"签订日期\",\"tag\":\"signDate\","
                + "\"bindingPath\":\"header.signDate\",\"date\":{\"format\":\"YYYY年MM月DD日\",\"fullDate\":\"2020-01-01\"}}}]"));
        JSONObject snapshot = new JSONObject().fluentPut("id", "inline").fluentPut("body", body).fluentPut("documentStyle", new JSONObject());
        JSONObject filled = AjWordSnapshotFiller.fill(snapshot, java.util.Collections.singletonMap("header",
                java.util.Collections.singletonList(new JSONObject().fluentPut("signDate", " 2024-5-1 "))));
        // 断言：填数后软分页随字符保留；日期按格式显示，date.fullDate 同步更新
        JSONObject filledBody = filled.getJSONObject("body");
        assertEquals(java.util.Collections.singletonList(3), filledBody.getJSONArray("renderedPageBreaks"));
        assertTrue(filledBody.getString("dataStream").contains("\r2024年05月01日\r"), filledBody.getString("dataStream"));
        JSONObject date = filledBody.getJSONArray("customRanges").stream().map(o -> (JSONObject) o)
                .filter(o -> o.getIntValue("rangeType") == 2).findFirst().get().getJSONObject("properties");
        assertEquals("2024-5-1", date.getString("sdtValue"));
        assertEquals("2024-5-1", date.getJSONObject("date").getString("fullDate"));

        // 调用
        byte[] docx = AjWordDocxWriter.write(filled, null);

        // 断言：文字与制表符、分页按顺序；软分页写成 w:lastRenderedPageBreak，只有一个硬分页
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            String xml = document.getDocument().xmlText();
            int tab = xml.indexOf("<w:tab/>");
            int soft = xml.indexOf("<w:lastRenderedPageBreak/>");
            int hard = xml.indexOf("w:type=\"page\"");
            assertTrue(xml.indexOf("甲") < tab && tab < xml.indexOf("乙") && xml.indexOf("乙") < soft && soft < xml.indexOf("丙"), xml);
            assertTrue(xml.indexOf("丙") < hard && hard < xml.indexOf("丁") && hard == xml.lastIndexOf("w:type=\"page\""), xml);
            // 不安全的链接按普通文字写出，书签链接写成 w:anchor
            assertFalse(xml.contains("javascript"), xml);
            assertEquals(0, document.getHyperlinks().length);
            assertTrue(xml.contains("w:anchor=\"bm\""), xml);
            assertEquals("坏链书签", document.getParagraphs().get(1).getText());
        }
    }

    @Test
    public void testWrite_dateFullDate() throws Exception {
        // 准备参数：日期控件的 date.fullDate 为 ISO 日期
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(salesRows()));
        JSONObject sdt = snapshot.getJSONObject("body").getJSONArray("customRanges").getJSONObject(0);
        sdt.getJSONObject("properties").fluentPut("kind", "date").fluentPut("yudaoKind", "date")
                .put("date", new JSONObject().fluentPut("fullDate", "2024-05-01").fluentPut("format", "YYYY/MM/DD"));

        // 调用
        byte[] docx = AjWordDocxWriter.write(snapshot, null);

        // 断言：w:date 带 w:fullDate、格式，导回时日期不丢
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            String xml = document.getParagraphs().get(2).getCTP().xmlText();
            assertTrue(xml.contains("w:fullDate=\"2024-05-01T00:00:00"), xml);
            assertTrue(xml.contains("YYYY/MM/DD"), xml);
        }
        JSONObject imported = AjWordDocxImporter.read(docx, null).getSnapshot();
        JSONObject properties = imported.getJSONObject("body").getJSONArray("customRanges").stream().map(o -> (JSONObject) o)
                .filter(o -> o.getIntValue("rangeType") == 2).findFirst().get().getJSONObject("properties");
        assertEquals("2024-05-01", properties.getJSONObject("date").getString("fullDate"));
    }

    @Test
    public void testWrite_invalidFullDate() throws Exception {
        // 准备参数：日期控件的 date.fullDate 格式像日期，但不是有效日期
        JSONObject snapshot = AjWordSnapshotFiller.fill(template(), data(salesRows()));
        JSONObject sdt = snapshot.getJSONObject("body").getJSONArray("customRanges").getJSONObject(0);
        sdt.getJSONObject("properties").fluentPut("kind", "date").fluentPut("yudaoKind", "date")
                .put("date", new JSONObject().fluentPut("fullDate", "2024-02-30").fluentPut("format", "YYYY-MM-DD"));

        // 调用：不因单个日期失败
        byte[] docx = AjWordDocxWriter.write(snapshot, null);

        // 断言：省略 w:fullDate，可见文字照常
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(docx))) {
            String xml = document.getParagraphs().get(2).getCTP().xmlText();
            assertTrue(xml.contains("w:date"), xml);
            assertFalse(xml.contains("w:fullDate"), xml);
            assertFalse(document.getParagraphs().get(2).getText().isEmpty(), xml);
        }
    }

    private static List<String> texts(XWPFTableRow row) {
        return row.getTableCells().stream().map(XWPFTableCell::getText).collect(Collectors.toList());
    }

}
